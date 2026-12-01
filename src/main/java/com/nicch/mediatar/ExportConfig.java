package com.nicch.mediatar;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Immutable-by-convention DTO holding validated FFmpeg rendering parameters and
 * the asynchronous log/completion callback for a timeline export job.
 */
public class ExportConfig {
    public static final Pattern RESOLUTION_PATTERN = Pattern.compile("^\\d{2,5}x\\d{2,5}$");
    public static final Pattern BITRATE_PATTERN = Pattern.compile("^\\d+[kKmM]?$");
    public static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$");

    private static final Set<String> ALLOWED_VIDEO_CODECS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList("libx264", "libx265", "vp9", "mpeg4"))
    );
    private static final Set<String> ALLOWED_AUDIO_CODECS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList("aac", "mp3", "flac", "libvorbis", "libopus", "pcm_s16le", "copy"))
    );
    private static final Set<String> ALLOWED_FORMATS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(".mp4", ".mkv", ".webm", ".avi", ".mov", ".3gp", ".mp3", ".aac", ".m4a", ".flac", ".ogg"))
    );

    private String resolution;
    private int framerate;
    private String videoBitrate;
    private String audioBitrate;
    private String videoCodec;
    private String audioCodec;
    private String format;
    private File destinationFile;
    private LogCallback callback;

    public interface LogCallback {
        void onLog(String message);
        void onComplete(boolean success, File outputFile);
    }

    public ExportConfig(String resolution, int framerate, String videoBitrate, String audioBitrate,
                        String videoCodec, String audioCodec, String format,
                        File destinationFile, LogCallback callback) {
        this.resolution = resolution;
        this.framerate = framerate;
        this.videoBitrate = videoBitrate;
        this.audioBitrate = audioBitrate;
        this.videoCodec = videoCodec;
        this.audioCodec = audioCodec;
        this.format = format;
        this.destinationFile = destinationFile;
        this.callback = callback;
    }

    public String getResolution() { return resolution; }
    public int getFramerate() { return framerate; }
    public String getVideoBitrate() { return videoBitrate; }
    public String getAudioBitrate() { return audioBitrate; }
    public String getVideoCodec() { return videoCodec; }
    public String getAudioCodec() { return audioCodec; }
    public String getFormat() { return format; }
    public File getDestinationFile() { return destinationFile; }
    public LogCallback getCallback() { return callback; }

    public boolean isAudioOnlyFormat() {
        if (format == null) return false;
        String f = format.toLowerCase(Locale.ROOT);
        return f.endsWith(".mp3") || f.endsWith(".aac") || f.endsWith(".m4a") || f.endsWith(".flac") || f.endsWith(".ogg");
    }

    /**
     * Validates all export parameters against strict allowlists and patterns to prevent
     * malformed or injected values from reaching FFmpeg arguments and filtergraphs.
     */
    public void validate() {
        if (destinationFile == null) {
            throw new IllegalArgumentException("Destination file must not be null.");
        }
        if (format == null || !ALLOWED_FORMATS.contains(format.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Unsupported container format: " + format);
        }
        if (audioCodec == null || !ALLOWED_AUDIO_CODECS.contains(audioCodec)) {
            throw new IllegalArgumentException("Unsupported audio codec: " + audioCodec);
        }
        if (audioBitrate == null || !BITRATE_PATTERN.matcher(audioBitrate).matches()) {
            throw new IllegalArgumentException("Invalid audio bitrate (expected e.g. 192k): " + audioBitrate);
        }
        if (!isAudioOnlyFormat()) {
            if (resolution == null || !RESOLUTION_PATTERN.matcher(resolution).matches()) {
                throw new IllegalArgumentException("Invalid resolution (expected WIDTHxHEIGHT): " + resolution);
            }
            if (framerate <= 0 || framerate > 240) {
                throw new IllegalArgumentException("Framerate must be between 1 and 240 fps: " + framerate);
            }
            if (videoCodec == null || !ALLOWED_VIDEO_CODECS.contains(videoCodec)) {
                throw new IllegalArgumentException("Unsupported video codec: " + videoCodec);
            }
            if (videoBitrate == null || !BITRATE_PATTERN.matcher(videoBitrate).matches()) {
                throw new IllegalArgumentException("Invalid video bitrate (expected e.g. 5000k or 5M): " + videoBitrate);
            }
        }
    }
}
