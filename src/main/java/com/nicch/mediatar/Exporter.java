package com.nicch.mediatar;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Multi-pass native FFmpeg rendering engine that normalizes timeline clips,
 * generates black/thumbnail gap segments, composites V2 PiP and T1 text overlays,
 * and mixes audio tracks into the final container on a background daemon thread.
 */
public class Exporter {

    private static final java.util.Set<String> AUDIO_EXTS = new java.util.HashSet<>(
        java.util.Arrays.asList(".mp3", ".wav", ".aac", ".m4a", ".flac", ".ogg", ".wma")
    );

    /**
     * Handle for an asynchronous timeline export, supporting cooperative and forced
     * cancellation of the active FFmpeg subprocess.
     */
    public static class ExportHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private final AtomicReference<Process> activeProcess = new AtomicReference<>();

        public void cancel() {
            cancelled.set(true);
            Process p = activeProcess.getAndSet(null);
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
        }

        public boolean isCancelled() {
            return cancelled.get();
        }

        void setActiveProcess(Process process) {
            activeProcess.set(process);
            if (cancelled.get() && process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }

        void clearActiveProcess(Process process) {
            activeProcess.compareAndSet(process, null);
        }

        void checkCancelled() throws InterruptedException {
            if (cancelled.get()) {
                throw new InterruptedException("Export cancelled by user.");
            }
        }
    }

    public static ExportHandle exportTimeline(List<MainWorkhorse.TimelineTrack> tracks, ExportConfig config) {
        ExportHandle handle = new ExportHandle();
        Thread worker = new Thread(() -> {
            long startTime = System.currentTimeMillis();
            File tempDir = null;
            try {
                if (config == null) {
                    throw new IllegalArgumentException("ExportConfig must not be null.");
                }
                config.validate();
                if (tracks == null) {
                    throw new IllegalArgumentException("Timeline tracks must not be null.");
                }
                handle.checkCancelled();

                tempDir = Files.createTempDirectory("mediatar_export").toFile();
                File audioThumbnail = getAudioThumbnailPath(tempDir);
                AppLog.info("RENDER", "Starting export -> " + config.getDestinationFile().getName()
                        + " (" + config.getResolution() + " @ " + config.getFramerate() + "fps)");

                boolean audioOnlyOutput = config.isAudioOnlyFormat();
                File v1Master = null;

                // Phase 1: Process V1 as the primary video track
                List<MainWorkhorse.TimelineTrack> videoTracks = tracks.stream().filter(t -> t.getType() == MainWorkhorse.TrackType.VIDEO).collect(java.util.stream.Collectors.toList());
                MainWorkhorse.TimelineTrack v1 = videoTracks.size() > 0 ? videoTracks.get(0) : null;
                MainWorkhorse.TimelineTrack v2 = videoTracks.size() > 1 ? videoTracks.get(1) : null;

                if (!audioOnlyOutput && v1 != null && !v1.getClips().isEmpty()) {
                    v1Master = processVideoTrack(v1, tempDir, "v1", config, audioThumbnail, handle);
                }

                // Gather all audio tracks (A1/A2)
                List<File> audioMasters = new ArrayList<>();
                for (int i = 0; i < tracks.size(); i++) {
                    handle.checkCancelled();
                    MainWorkhorse.TimelineTrack track = tracks.get(i);
                    if (track != null && track.getType() == MainWorkhorse.TrackType.AUDIO && !track.getClips().isEmpty()) {
                        String prefix = "track_" + i;
                        File aMaster = processAudioTrack(track, tempDir, prefix, config, audioThumbnail, handle);
                        if (aMaster != null && aMaster.exists()) {
                            audioMasters.add(aMaster);
                        }
                    }
                }
                
                // Extract audio from V2 clips so they mix correctly in the final output
                if (v2 != null && !v2.getClips().isEmpty()) {
                    handle.checkCancelled();
                    File v2AudioMaster = processAudioTrack(v2, tempDir, "v2_audio", config, audioThumbnail, handle);
                    if (v2AudioMaster != null && v2AudioMaster.exists()) {
                        audioMasters.add(v2AudioMaster);
                    }
                }

                // Phase 3.5: Apply Overlays (V2 PiP and Text) directly onto v1Master
                MainWorkhorse.TimelineTrack t1 = tracks.stream().filter(t -> t.getType() == MainWorkhorse.TrackType.TEXT).findFirst().orElse(null);
                boolean hasText = t1 != null && !t1.getClips().isEmpty();
                boolean hasV2 = v2 != null && !v2.getClips().isEmpty();
                boolean needsOverlay = !audioOnlyOutput && (hasText || hasV2);

                if (v1Master != null && needsOverlay) {
                    v1Master = processOverlayPass(t1, v2, v1Master, tempDir, "v1_overlaid", config, handle);
                } else if (v1Master == null && !audioMasters.isEmpty() && needsOverlay) {
                    // Audio-only timeline exported with overlays (audioMasters.get(0) contains the audio thumbnail video)
                    File baseVideo = audioMasters.get(0);
                    File overlaid = processOverlayPass(t1, v2, baseVideo, tempDir, "audio_overlaid", config, handle);
                    audioMasters.set(0, overlaid);
                } else if (v1Master == null && audioMasters.isEmpty() && needsOverlay) {
                    // Overlay-only timeline (e.g. T1 text or V2 PiP without V1 or audio tracks)
                    double maxOverlayEnd = 0.0;
                    if (t1 != null) {
                        for (MainWorkhorse.TimelineClip c : t1.getClips()) {
                            maxOverlayEnd = Math.max(maxOverlayEnd, c.getStartSeconds() + c.getDurationSeconds());
                        }
                    }
                    if (v2 != null) {
                        for (MainWorkhorse.TimelineClip c : v2.getClips()) {
                            maxOverlayEnd = Math.max(maxOverlayEnd, c.getStartSeconds() + c.getDurationSeconds());
                        }
                    }
                    File blankBase = generateBlankVideo(tempDir, "overlay_base", Math.max(0.5, maxOverlayEnd), config, handle);
                    v1Master = processOverlayPass(t1, v2, blankBase, tempDir, "v1_overlaid", config, handle);
                }

                handle.checkCancelled();

                // Phase 4: Final Mixdown
                List<String> mixCmd = new ArrayList<>();
                mixCmd.add("ffmpeg");
                mixCmd.add("-hide_banner");
                mixCmd.add("-y");

                if (v1Master != null) {
                    mixCmd.add("-i"); mixCmd.add(v1Master.getAbsolutePath());
                }
                for (File a : audioMasters) {
                    mixCmd.add("-i"); mixCmd.add(a.getAbsolutePath());
                }

                if (v1Master == null && audioMasters.isEmpty()) {
                    throw new Exception("Timeline is empty — nothing to render!");
                }

                // Build audio mixing
                List<String> audioLabels = new ArrayList<>();
                if (v1Master != null) {
                    audioLabels.add("[0:a]"); // merged video track embedded audio
                }
                for (int i = 0; i < audioMasters.size(); i++) {
                    int inputIdx = (v1Master != null ? 1 : 0) + i;
                    audioLabels.add("[" + inputIdx + ":a]");
                }

                int firstAudioIdx = (v1Master != null) ? 1 : 0;
                boolean hasVideoOutput = !config.isAudioOnlyFormat()
                        && (v1Master != null || !audioMasters.isEmpty());

                if (audioLabels.size() > 1) {
                    StringBuilder filterComplex = new StringBuilder();
                    for (String label : audioLabels) filterComplex.append(label);
                    filterComplex.append("amix=inputs=").append(audioLabels.size())
                                 .append(":duration=longest:dropout_transition=3[aout]");
                    mixCmd.add("-filter_complex"); mixCmd.add(filterComplex.toString());
                    if (v1Master != null) {
                        mixCmd.add("-map"); mixCmd.add("0:v");
                    } else if (hasVideoOutput) {
                        mixCmd.add("-map"); mixCmd.add(firstAudioIdx + ":v");
                    }
                    mixCmd.add("-map"); mixCmd.add("[aout]");
                } else if (audioLabels.size() == 1) {
                    if (v1Master != null) {
                        mixCmd.add("-map"); mixCmd.add("0:v");
                        mixCmd.add("-map"); mixCmd.add("0:a?");
                    } else {
                        if (hasVideoOutput) { mixCmd.add("-map"); mixCmd.add(firstAudioIdx + ":v"); }
                        mixCmd.add("-map"); mixCmd.add(firstAudioIdx + ":a");
                    }
                } else {
                    if (v1Master != null) { mixCmd.add("-map"); mixCmd.add("0:v"); }
                }

                // Codec settings: v1Master is already encoded at final video settings
                if (hasVideoOutput) {
                    mixCmd.add("-c:v"); mixCmd.add("copy");
                }
                mixCmd.add("-c:a"); mixCmd.add(config.getAudioCodec());
                mixCmd.add("-b:a"); mixCmd.add(config.getAudioBitrate());

                mixCmd.add(config.getDestinationFile().getAbsolutePath());

                log(config, "\n▶ Final Mixdown...");
                runProcess(mixCmd, config, handle);

                long endTime = System.currentTimeMillis();
                long durationSec = (endTime - startTime) / 1000;
                log(config, String.format("\n✅ Export completed successfully in %d seconds.", durationSec));
                AppLog.info("RENDER", "Output saved -> " + config.getDestinationFile().getAbsolutePath());

                if (config.getCallback() != null) {
                    config.getCallback().onComplete(true, config.getDestinationFile());
                }

            } catch (Exception e) {
                if (!handle.isCancelled()) {
                    AppLog.error("RENDER", "Export failed", e);
                    if (config != null && config.getCallback() != null) {
                        config.getCallback().onLog("🔴 ERROR: " + e.getMessage());
                    }
                } else {
                    log(config, "⚠ Export cancelled.");
                }
                if (config != null && config.getCallback() != null) {
                    config.getCallback().onComplete(false, null);
                }
            } finally {
                if (tempDir != null && tempDir.exists()) {
                    log(config, "🧹 Cleaning up temporary files...");
                    deleteRecursively(tempDir);
                }
            }
        }, "mediatar-export-worker");
        worker.setDaemon(true);
        worker.start();
        return handle;
    }

    // ─── Overlay Track Processing ────────────────────────────────────────────────
    private static File processOverlayPass(MainWorkhorse.TimelineTrack t1, MainWorkhorse.TimelineTrack v2, File v1Master, File tempDir, String prefix, ExportConfig config, ExportHandle handle) throws Exception {
        handle.checkCancelled();
        log(config, "\n── Applying Overlays (PiP / Text) ──");
        File textOut = new File(tempDir, prefix + "_master.mp4");
        
        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        cmd.add("-i"); cmd.add(v1Master.getAbsolutePath());
        
        List<File> v2ProcessedClips = new ArrayList<>();
        List<MainWorkhorse.TimelineClip> v2ValidClips = new ArrayList<>();
        if (v2 != null && !v2.getClips().isEmpty()) {
            int clipIdx = 0;
            for (MainWorkhorse.TimelineClip clip : v2.getClips()) {
                handle.checkCancelled();
                if (clip.getMediaItem() == null || clip.getMediaItem().getFile() == null) continue;
                boolean srcIsAudio = isAudioOnlyFile(clip.getMediaItem().getFile().getName());
                // Use processVideoClip instead of processPiPClip so V2 gets the same aspect ratio/padding as V1
                File processed = srcIsAudio
                    ? processAudioAsVideoClip(clip, tempDir, "v2_pip_" + clipIdx, config, null, handle)
                    : processVideoClip(clip, tempDir, "v2_pip_" + clipIdx, config, handle);
                v2ProcessedClips.add(processed);
                v2ValidClips.add(clip);
                // itsoffset shifts the input PTS by +startSeconds so the clip
                // lines up with the global timeline inside filter_complex
                cmd.add("-itsoffset"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getStartSeconds()));
                cmd.add("-i"); cmd.add(processed.getAbsolutePath());
                clipIdx++;
            }
        }
        
        StringBuilder filter = new StringBuilder();
        String currentPad = "[0:v]";
        int inputIdx = 1;
        int v2Idx = 0;

        if (!v2ProcessedClips.isEmpty()) {
            for (MainWorkhorse.TimelineClip clip : v2ValidClips) {
                String inPad = "[" + inputIdx + ":v]";
                String scalePad = "[v2_scale_" + v2Idx + "]";
                String outPad = "[ov_" + v2Idx + "]";
                
                double s = Math.max(0.05, clip.getScale());
                filter.append(String.format(java.util.Locale.US, "%sscale=iw*%.4f:ih*%.4f%s;", inPad, s, s, scalePad));
                
                String xExpr = buildOverlayAxisExpr('W', 'w', clip.getPosX(), 640.0);
                String yExpr = buildOverlayAxisExpr('H', 'h', clip.getPosY(), 360.0);
                
                double start = clip.getStartSeconds();
                double end = start + clip.getDurationSeconds();
                filter.append(String.format(java.util.Locale.US,
                    "%s%soverlay=x='%s':y='%s':enable='between(t,%.3f,%.3f)'%s;",
                    currentPad, scalePad, xExpr, yExpr, start, end, outPad));
                
                currentPad = outPad;
                inputIdx++;
                v2Idx++;
            }
        }
        
        boolean hasText = false;
        StringBuilder textFilters = new StringBuilder();
        if (t1 != null && !t1.getClips().isEmpty()) {
            int clipIdx = 0;
            for (MainWorkhorse.TimelineClip clip : t1.getClips()) {
                if (clip.getTextContent() == null || clip.getTextContent().trim().isEmpty()) continue;
                hasText = true;
                File textFile = new File(tempDir, prefix + "_text_" + clipIdx + ".txt");
                java.nio.file.Files.writeString(textFile.toPath(), clip.getTextContent(), StandardCharsets.UTF_8);
                
                String color = sanitizeHexColor(clip.getTextColor());
                int size = Math.max(8, Math.min(512, clip.getFontSize()));
                double opacity = clip.getOpacity();
                if (opacity <= 0.0) opacity = 1.0;
                double start = clip.getStartSeconds();
                double end = start + clip.getDurationSeconds();
                
                String escapedPath = escapeFilterPath(textFile.getAbsolutePath());
                
                // Find a usable font — fall back through common Linux locations
                String fontFile = findFontFile();
                String fontOption = fontFile != null ? ":fontfile='" + escapeFilterPath(fontFile) + "'" : "";
                
                if (textFilters.length() > 0) textFilters.append(",");
                textFilters.append(String.format(java.util.Locale.US,
                    "drawtext=textfile='%s'%s:fontcolor=%s:fontsize=%d:alpha=%.2f:x=(w-text_w)/2:y=(h-text_h)/2:shadowcolor=black@%.2f:shadowx=3:shadowy=3:enable='between(t,%.3f,%.3f)'",
                    escapedPath, fontOption, color, size, opacity, Math.min(0.8, opacity), start, end));
                clipIdx++;
            }
        }

        if (v2ProcessedClips.isEmpty() && !hasText) return v1Master;
        
        if (v2ProcessedClips.isEmpty() && hasText) {
            // Text-only
            cmd.add("-filter_complex"); cmd.add("[0:v]" + textFilters.toString() + "[outv]");
            cmd.add("-map"); cmd.add("[outv]");
            cmd.add("-map"); cmd.add("0:a?");
        } else if (!v2ProcessedClips.isEmpty() && !hasText) {
            filter.setLength(filter.length() - 1);
            cmd.add("-filter_complex"); cmd.add(filter.toString());
            cmd.add("-map"); cmd.add(currentPad);
            cmd.add("-map"); cmd.add("0:a?");
        } else if (!v2ProcessedClips.isEmpty() && hasText) {
            filter.append(currentPad).append(textFilters.toString()).append("[outv]");
            cmd.add("-filter_complex"); cmd.add(filter.toString());
            cmd.add("-map"); cmd.add("[outv]");
            cmd.add("-map"); cmd.add("0:a?");
        }
        
        cmd.add("-c:a"); cmd.add("copy");
        cmd.add("-c:v"); cmd.add(config.getVideoCodec());
        cmd.add("-b:v"); cmd.add(config.getVideoBitrate());
        addVideoPresetIfSupported(cmd, config.getVideoCodec());
        cmd.add(textOut.getAbsolutePath());
        
        runProcess(cmd, config, handle);
        return textOut;
    }

    // ─── Video Track Processing ────────────────────────────────────────────────
    private static File processVideoTrack(MainWorkhorse.TimelineTrack track, File tempDir,
                                          String prefix, ExportConfig config, File audioThumbnail, ExportHandle handle) throws Exception {
        log(config, "\n── Processing Video Track: " + prefix.toUpperCase() + " ──");
        List<MainWorkhorse.TimelineClip> clips = new ArrayList<>(track.getClips());
        clips.sort(Comparator.comparingDouble(c -> c.getStartSeconds()));

        File concatList = new File(tempDir, prefix + "_concat.txt");
        double currentTime = 0;
        int clipIdx = 0;

        try (PrintWriter writer = new PrintWriter(concatList, StandardCharsets.UTF_8)) {
            for (MainWorkhorse.TimelineClip clip : clips) {
                handle.checkCancelled();
                if (clip.getMediaItem() == null || clip.getMediaItem().getFile() == null) continue;
                if (clip.getStartSeconds() > currentTime + 0.001) {
                    double gapDuration = clip.getStartSeconds() - currentTime;
                    log(config, "  ⬛ Generating " + String.format(java.util.Locale.US, "%.2f", gapDuration) + "s black gap...");
                    File gapFile = generateBlankVideo(tempDir, prefix + "_gap_" + clipIdx, gapDuration, config, handle);
                    writer.println("file '" + escapeConcatPath(gapFile.getAbsolutePath()) + "'");
                }

                log(config, "  🎬 Rendering: " + clip.getAliasName());
                boolean srcIsAudio = isAudioOnlyFile(clip.getMediaItem().getFile().getName());
                File processedClip = srcIsAudio
                    ? processAudioAsVideoClip(clip, tempDir, prefix + "_clip_" + clipIdx, config, audioThumbnail, handle)
                    : processVideoClip(clip, tempDir, prefix + "_clip_" + clipIdx, config, handle);
                writer.println("file '" + escapeConcatPath(processedClip.getAbsolutePath()) + "'");

                double safeSpeed = Math.max(0.25, Math.min(4.0, clip.getPlaybackSpeed()));
                currentTime = clip.getStartSeconds() + (clip.getDurationSeconds() / safeSpeed);
                clipIdx++;
            }
        }

        if (clipIdx == 0) {
            return null;
        }

        File masterFile = new File(tempDir, prefix + "_master.mp4");
        log(config, "  📎 Concatenating " + clipIdx + " segment(s) for " + prefix.toUpperCase());
        List<String> cmd = buildConcatCmd(concatList, masterFile);
        runProcess(cmd, config, handle);
        return masterFile;
    }

    // ─── Audio Track Processing ────────────────────────────────────────────────
    // Audio tracks now produce .mp4 with the thumbnail image as video so the
    // thumbnail shows in the final output whenever only audio is playing.
    private static File processAudioTrack(MainWorkhorse.TimelineTrack track, File tempDir,
                                          String prefix, ExportConfig config, File audioThumbnail, ExportHandle handle) throws Exception {
        log(config, "\n── Processing Audio Track: " + prefix.toUpperCase() + " ──");
        List<MainWorkhorse.TimelineClip> clips = new ArrayList<>(track.getClips());
        clips.sort(Comparator.comparingDouble(c -> c.getStartSeconds()));

        File concatList = new File(tempDir, prefix + "_concat.txt");
        double currentTime = 0;
        int clipIdx = 0;

        try (PrintWriter writer = new PrintWriter(concatList, StandardCharsets.UTF_8)) {
            for (MainWorkhorse.TimelineClip clip : clips) {
                handle.checkCancelled();
                if (clip.getMediaItem() == null || clip.getMediaItem().getFile() == null) continue;
                if (clip.getStartSeconds() > currentTime + 0.001) {
                    double gapDuration = clip.getStartSeconds() - currentTime;
                    log(config, "  🔇 Generating " + String.format(java.util.Locale.US, "%.2f", gapDuration) + "s thumbnail gap...");
                    File gapFile = generateAudioBackgroundVideo(tempDir, prefix + "_gap_" + clipIdx, gapDuration, config, audioThumbnail, handle);
                    writer.println("file '" + escapeConcatPath(gapFile.getAbsolutePath()) + "'");
                }

                log(config, "  🔊 Rendering audio: " + clip.getAliasName());
                File processedClip = processAudioAsVideoClip(clip, tempDir, prefix + "_clip_" + clipIdx, config, audioThumbnail, handle);
                writer.println("file '" + escapeConcatPath(processedClip.getAbsolutePath()) + "'");

                double safeSpeed = Math.max(0.25, Math.min(4.0, clip.getPlaybackSpeed()));
                currentTime = clip.getStartSeconds() + (clip.getDurationSeconds() / safeSpeed);
                clipIdx++;
            }
        }

        if (clipIdx == 0) {
            return null;
        }

        File masterFile = new File(tempDir, prefix + "_master.mp4");
        log(config, "  📎 Concatenating audio track segments...");
        List<String> cmd = buildConcatCmd(concatList, masterFile);
        runProcess(cmd, config, handle);
        return masterFile;
    }

    // ─── Individual Clip Processors ───────────────────────────────────────────
    // processPiPClip removed: V2 now uses processVideoClip to ensure identical padding to V1

    private static File processVideoClip(MainWorkhorse.TimelineClip clip, File tempDir,
                                         String name, ExportConfig config, ExportHandle handle) throws Exception {
        File out = new File(tempDir, name + ".mp4");
        double speed = Math.max(0.25, Math.min(4.0, clip.getPlaybackSpeed()));
        String res = config.getResolution().replace("x", ":");

        // Probe once so we can build the correct filter_complex ("[0:a?]" is invalid inside filtergraphs)
        boolean srcHasAudio = hasAudioStream(clip.getMediaItem().getFile()) && !clip.isMuted();

        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        cmd.add("-ss"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getMediaStartOffset()));
        cmd.add("-t"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getDurationSeconds()));
        cmd.add("-i"); cmd.add(clip.getMediaItem().getFile().getAbsolutePath());
        // Always add a silent fallback as input [1] for clips without audio
        cmd.add("-f"); cmd.add("lavfi");
        cmd.add("-i"); cmd.add("anullsrc=r=48000:cl=stereo");

        String vFilter = "scale=" + res + ":force_original_aspect_ratio=decrease,pad=" + res + ":(ow-iw)/2:(oh-ih)/2,fps=" + config.getFramerate() + ",format=yuv420p";
        if (speed != 1.0) vFilter += String.format(java.util.Locale.US, ",setpts=%.6f*PTS", 1.0 / speed);

        String aFilter = buildAtempoChain(speed) + ",aformat=sample_rates=48000:channel_layouts=stereo";
        // Use real audio if present, else fall back to silent anullsrc [1:a]
        String filterComplex = srcHasAudio
                ? "[0:v]" + vFilter + "[v];[0:a]" + aFilter + "[a]"
                : "[0:v]" + vFilter + "[v];[1:a]aformat=sample_rates=48000:channel_layouts=stereo[a]";

        cmd.add("-filter_complex"); cmd.add(filterComplex);
        cmd.add("-map"); cmd.add("[v]");
        cmd.add("-map"); cmd.add("[a]");
        cmd.add("-c:v"); cmd.add(config.getVideoCodec());
        cmd.add("-b:v"); cmd.add(config.getVideoBitrate());
        addVideoPresetIfSupported(cmd, config.getVideoCodec());
        cmd.add("-c:a"); cmd.add("aac");
        cmd.add("-b:a"); cmd.add(config.getAudioBitrate());
        cmd.add(out.getAbsolutePath());
        runProcess(cmd, config, handle);
        return out;
    }

    private static File processAudioAsVideoClip(MainWorkhorse.TimelineClip clip, File tempDir,
                                                 String name, ExportConfig config, File thumbnail, ExportHandle handle) throws Exception {
        File out = new File(tempDir, name + ".mp4");
        String res = config.getResolution().replace("x", ":");

        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        // Loop the thumbnail image as video source
        cmd.add("-loop"); cmd.add("1");
        cmd.add("-framerate"); cmd.add(String.valueOf(config.getFramerate()));
        if (thumbnail != null && thumbnail.exists()) {
            cmd.add("-i"); cmd.add(thumbnail.getAbsolutePath());
        } else {
            cmd.add("-f"); cmd.add("lavfi");
            cmd.add("-i"); cmd.add("color=c=#004455:s=" + config.getResolution() + ":r=" + config.getFramerate());
        }
        // Add actual audio
        cmd.add("-ss"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getMediaStartOffset()));
        cmd.add("-t"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getDurationSeconds()));
        cmd.add("-i"); cmd.add(clip.getMediaItem().getFile().getAbsolutePath());

        String vFilter = "scale=" + res + ":force_original_aspect_ratio=decrease,pad=" + res + ":(ow-iw)/2:(oh-ih)/2,fps=" + config.getFramerate() + ",format=yuv420p";
        double speed = Math.max(0.25, Math.min(4.0, clip.getPlaybackSpeed()));
        String aFilter = buildAtempoChain(speed) + ",aformat=sample_rates=48000:channel_layouts=stereo";

        cmd.add("-filter_complex"); cmd.add("[0:v]" + vFilter + "[v];[1:a]" + aFilter + "[a]");
        cmd.add("-map"); cmd.add("[v]");
        cmd.add("-map"); cmd.add("[a]");
        cmd.add("-t"); cmd.add(String.format(java.util.Locale.US, "%.3f", clip.getDurationSeconds() / speed));
        cmd.add("-c:v"); cmd.add(config.getVideoCodec());
        cmd.add("-b:v"); cmd.add(config.getVideoBitrate());
        addVideoPresetIfSupported(cmd, config.getVideoCodec());
        cmd.add("-c:a"); cmd.add("aac");
        cmd.add("-b:a"); cmd.add(config.getAudioBitrate());
        cmd.add(out.getAbsolutePath());
        runProcess(cmd, config, handle);
        return out;
    }

    // ─── Gap Generators ───────────────────────────────────────────────────────
    private static File generateBlankVideo(File tempDir, String name, double duration, ExportConfig config, ExportHandle handle) throws Exception {
        File out = new File(tempDir, name + ".mp4");
        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        cmd.add("-f"); cmd.add("lavfi");
        cmd.add("-i"); cmd.add("color=c=black:s=" + config.getResolution() + ":r=" + config.getFramerate());
        cmd.add("-f"); cmd.add("lavfi");
        cmd.add("-i"); cmd.add("anullsrc=r=48000:cl=stereo");
        cmd.add("-t"); cmd.add(String.format(java.util.Locale.US, "%.3f", duration));
        cmd.add("-c:v"); cmd.add(config.getVideoCodec());
        addVideoPresetIfSupported(cmd, config.getVideoCodec());
        cmd.add("-c:a"); cmd.add("aac");
        cmd.add(out.getAbsolutePath());
        runProcess(cmd, config, handle);
        return out;
    }

    /** Generates a video segment using the audio thumbnail image (or dark fallback) with silent audio.
     *  Used to fill gaps between clips on audio tracks so all segments are .mp4 for concat. */
    private static File generateAudioBackgroundVideo(File tempDir, String name, double duration,
                                                     ExportConfig config, File thumbnail, ExportHandle handle) throws Exception {
        File out = new File(tempDir, name + ".mp4");
        String res = config.getResolution().replace("x", ":");
        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        cmd.add("-loop"); cmd.add("1");
        cmd.add("-framerate"); cmd.add(String.valueOf(config.getFramerate()));
        if (thumbnail != null && thumbnail.exists()) {
            cmd.add("-i"); cmd.add(thumbnail.getAbsolutePath());
        } else {
            cmd.add("-f"); cmd.add("lavfi");
            cmd.add("-i"); cmd.add("color=c=#1a1a2e:s=" + config.getResolution() + ":r=" + config.getFramerate());
        }
        cmd.add("-f"); cmd.add("lavfi");
        cmd.add("-i"); cmd.add("anullsrc=r=48000:cl=stereo");
        String vFilter = "scale=" + res + ":force_original_aspect_ratio=decrease,pad=" + res
                + ":(ow-iw)/2:(oh-ih)/2,fps=" + config.getFramerate() + ",format=yuv420p";
        cmd.add("-filter_complex");
        cmd.add("[0:v]" + vFilter + "[v];[1:a]aformat=sample_rates=48000:channel_layouts=stereo[a]");
        cmd.add("-map"); cmd.add("[v]");
        cmd.add("-map"); cmd.add("[a]");
        cmd.add("-t"); cmd.add(String.format(java.util.Locale.US, "%.3f", duration));
        cmd.add("-c:v"); cmd.add(config.getVideoCodec());
        cmd.add("-b:v"); cmd.add(config.getVideoBitrate());
        addVideoPresetIfSupported(cmd, config.getVideoCodec());
        cmd.add("-c:a"); cmd.add("aac");
        cmd.add("-b:a"); cmd.add(config.getAudioBitrate());
        cmd.add(out.getAbsolutePath());
        runProcess(cmd, config, handle);
        return out;
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────
    private static List<String> buildConcatCmd(File concatList, File masterFile) {
        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-hide_banner"); cmd.add("-y");
        cmd.add("-f"); cmd.add("concat");
        cmd.add("-safe"); cmd.add("0");
        cmd.add("-i"); cmd.add(concatList.getAbsolutePath());
        cmd.add("-c"); cmd.add("copy");
        cmd.add(masterFile.getAbsolutePath());
        return cmd;
    }


    /** Returns true if the given file contains at least one audio stream. */
    private static boolean hasAudioStream(File file) {
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(
                "ffprobe", "-hide_banner", "-loglevel", "error",
                "-select_streams", "a",
                "-show_entries", "stream=codec_type",
                "-of", "default=noprint_wrappers=1",
                file.getAbsolutePath()
            );
            pb.redirectErrorStream(true);
            p = pb.start();
            String output;
            try (java.io.InputStream is = p.getInputStream()) {
                output = new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
            if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return !output.isEmpty();
        } catch (Exception e) {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
            return false; // assume no audio if probe fails
        }
    }

    private static boolean isAudioOnlyFile(String filename) {
        String lower = filename.toLowerCase();
        for (String ext : AUDIO_EXTS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    /**
     * Builds a chained FFmpeg {@code atempo} filter expression covering {@code [0.25, 4.0]}.
     * Why: FFmpeg's {@code atempo} filter rejects values below {@code 0.5} (and older builds
     * cap at {@code 2.0}), so extreme speeds must be factored into sequential stages to keep
     * audio duration synchronized with {@code setpts}.
     */
    static String buildAtempoChain(double speed) {
        double remaining = Math.max(0.25, Math.min(4.0, speed));
        StringBuilder chain = new StringBuilder();
        while (remaining < 0.5) {
            if (chain.length() > 0) chain.append(",");
            chain.append("atempo=0.5");
            remaining /= 0.5;
        }
        while (remaining > 2.0) {
            if (chain.length() > 0) chain.append(",");
            chain.append("atempo=2.0");
            remaining /= 2.0;
        }
        if (chain.length() > 0) chain.append(",");
        chain.append(String.format(java.util.Locale.US, "atempo=%.4f", remaining));
        return chain.toString();
    }

    static void addVideoPresetIfSupported(List<String> cmd, String videoCodec) {
        if ("libx264".equals(videoCodec) || "libx265".equals(videoCodec)) {
            cmd.add("-preset");
            cmd.add("fast");
        }
    }

    /**
     * Converts inspector pixel offsets (measured against a 640x360 half-span) into a
     * resolution-independent FFmpeg overlay expression so PiP alignment stays consistent
     * across 720p, 1080p, 2K, and 4K outputs.
     */
    static String buildOverlayAxisExpr(char canvasDim, char overlayDim, double posOffset, double referenceHalfSpan) {
        double normalized = posOffset / referenceHalfSpan;
        return String.format(java.util.Locale.US, "(%c/2)+(%.4f*%c/2)-(%c/2)", canvasDim, normalized, canvasDim, overlayDim);
    }

    static String sanitizeHexColor(String color) {
        if (color != null && ExportConfig.HEX_COLOR_PATTERN.matcher(color.trim()).matches()) {
            return "0x" + color.trim().substring(1);
        }
        return "0xffffff";
    }

    static String escapeFilterPath(String path) {
        if (path == null) return "";
        return path.replace("\\", "/")
                   .replace(":", "\\:")
                   .replace("'", "\\'")
                   .replace("[", "\\[")
                   .replace("]", "\\]")
                   .replace(",", "\\,")
                   .replace(";", "\\;");
    }

    static String escapeConcatPath(String path) {
        if (path == null) return "";
        return path.replace("'", "'\\''");
    }

    private static void log(ExportConfig config, String message) {
        if (config != null && config.getCallback() != null) {
            config.getCallback().onLog(message);
        }
        if (message != null && !message.isBlank()) {
            AppLog.info("RENDER", message.trim());
        }
    }

    private static void logRaw(ExportConfig config, String message) {
        if (config != null && config.getCallback() != null) {
            config.getCallback().onLog(message);
        }
        if (message != null && !message.isBlank()) {
            AppLog.debug("FFMPEG", message.trim());
        }
    }

    private static void deleteRecursively(File target) {
        if (target == null || !target.exists()) return;
        File[] children = target.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        target.delete();
    }

    private static File getAudioThumbnailPath(File tempDir) {
        try (java.io.InputStream is = Exporter.class.getResourceAsStream("/com/nicch/mediatar/audio_thumbnail.png")) {
            if (is != null) {
                File out = new File(tempDir, "audio_thumbnail.png");
                Files.copy(is, out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return out;
            }
        } catch (Exception e) {
            AppLog.error("RENDER", "Failed to extract audio thumbnail", e);
        }
        return null;
    }

    /** Finds a usable TTF/OTF font for drawtext. Returns null if none found. */
    private static String findFontFile() {
        String[] candidates = {
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "/usr/share/fonts/truetype/freefont/FreeSans.ttf",
            "/usr/share/fonts/TTF/DejaVuSans.ttf",
            "/usr/share/fonts/dejavu/DejaVuSans.ttf"
        };
        for (String path : candidates) {
            if (new File(path).exists()) return path;
        }
        // Try fc-match as last resort
        try {
            Process p = new ProcessBuilder("fc-match", "--format=%{file}", "sans").start();
            try (java.io.InputStream is = p.getInputStream()) {
                String result = new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
                p.waitFor();
                if (!result.isEmpty() && new File(result).exists()) return result;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static void runProcess(List<String> cmd, ExportConfig config, ExportHandle handle) throws Exception {
        handle.checkCancelled();
        logRaw(config, "> " + String.join(" ", cmd));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        handle.setActiveProcess(p);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            long lastUpdate = System.currentTimeMillis();
            StringBuilder lastFrame = new StringBuilder();
            while ((line = reader.readLine()) != null) {
                long now = System.currentTimeMillis();
                if (line.startsWith("frame=")) {
                    // Throttle frame progress to every 500ms to prevent UI lockup
                    lastFrame = new StringBuilder(line);
                    if (now - lastUpdate > 500) {
                        logRaw(config, "  " + lastFrame);
                        lastUpdate = now;
                    }
                } else {
                    logRaw(config, line);
                }
            }
            // Always log the last frame update
            if (lastFrame.length() > 0) logRaw(config, "  " + lastFrame);
            int exitCode = p.waitFor();
            handle.checkCancelled();
            if (exitCode != 0) {
                throw new Exception("ffmpeg process exited with code " + exitCode + ". Check the log above.");
            }
        } finally {
            handle.clearActiveProcess(p);
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        }
    }
}
