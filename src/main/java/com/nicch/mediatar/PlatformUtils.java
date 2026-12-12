package com.nicch.mediatar;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Shared OS integration helpers for native command probing and desktop file manager launching.
 */
final class PlatformUtils {

    private static final String[] FILE_MANAGERS = {
        "nautilus", "nemo", "dolphin", "krusader", "thunar", "pcmanfm", "xdg-open"
    };

    private static volatile String cachedFileManager;
    private static volatile boolean ffmpegVersionProbed;
    private static volatile String cachedFfmpegVersion;

    private PlatformUtils() {
    }

    /**
     * Returns {@code true} if the given executable is available on {@code PATH}.
     */
    static boolean isCommandAvailable(String cmd) {
        if (cmd == null || cmd.trim().isEmpty()) {
            return false;
        }
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("which", cmd);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            p = pb.start();
            if (!p.waitFor(3, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
            return false;
        }
    }

    /**
     * Detects and caches the first available Linux desktop file manager (falling back to {@code xdg-open}).
     */
    static String detectFileManager() {
        String existing = cachedFileManager;
        if (existing != null) {
            return existing;
        }
        for (String fm : FILE_MANAGERS) {
            if (isCommandAvailable(fm)) {
                cachedFileManager = fm;
                return fm;
            }
        }
        cachedFileManager = "xdg-open";
        return cachedFileManager;
    }

    /**
     * Reveals {@code file} (or opens its parent directory) in the detected OS file manager.
     */
    static void openInFileManager(File file) throws IOException {
        if (file == null) {
            return;
        }
        String fm = detectFileManager();
        ProcessBuilder pb;
        if (("nautilus".equals(fm) || "nemo".equals(fm) || "dolphin".equals(fm)) && file.exists()) {
            pb = new ProcessBuilder(fm, "--select", file.getAbsolutePath());
        } else {
            File targetDir = file.isDirectory() ? file : file.getParentFile();
            if (targetDir == null || !targetDir.exists()) {
                return;
            }
            pb = new ProcessBuilder(fm, targetDir.getAbsolutePath());
        }
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        pb.start();
    }

    /**
     * Validates that {@code url} is a well-formed HTTP(S) URL with a non-empty host
     * and no embedded whitespace or ASCII control characters.
     */
    static boolean isValidHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        String trimmed = url.trim();
        String rest;
        if (trimmed.startsWith("https://")) {
            rest = trimmed.substring("https://".length());
        } else if (trimmed.startsWith("http://")) {
            rest = trimmed.substring("http://".length());
        } else {
            return false;
        }
        if (rest.isEmpty() || rest.startsWith("/")) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                return false;
            }
        }
        return true;
    }

    /**
     * Opens an HTTP(S) URL in the user's default Linux browser via {@code xdg-open}.
     */
    static void openUrl(String url) {
        if (!isValidHttpUrl(url)) {
            return;
        }
        String safeUrl = url.trim();
        try {
            ProcessBuilder pb = new ProcessBuilder("xdg-open", safeUrl);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.start();
        } catch (Exception e) {
            AppLog.warn("UI", "Could not open URL: " + safeUrl);
        }
    }

    /**
     * Probes and caches the installed {@code ffmpeg} version string (first token after
     * "ffmpeg version"), or returns {@code null} if {@code ffmpeg} is unavailable.
     */
    static String detectFfmpegVersion() {
        if (ffmpegVersionProbed) {
            return cachedFfmpegVersion;
        }
        String detected = null;
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("ffmpeg", "-version");
            pb.redirectErrorStream(true);
            p = pb.start();
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                String firstLine = reader.readLine();
                p.waitFor(2, TimeUnit.SECONDS);
                if (firstLine != null && firstLine.startsWith("ffmpeg version ")) {
                    String rest = firstLine.substring("ffmpeg version ".length()).trim();
                    int sp = rest.indexOf(' ');
                    detected = sp > 0 ? rest.substring(0, sp) : rest;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
        }
        cachedFfmpegVersion = detected;
        ffmpegVersionProbed = true;
        return detected;
    }

    /**
     * Checks whether {@code ffmpeg} and {@code ffprobe} are present on {@code PATH}.
     * Returns {@code null} when both are available, or an actionable install message if either is missing.
     */
    static String getMissingMediaToolsMessage() {
        boolean hasFfmpeg = isCommandAvailable("ffmpeg");
        boolean hasFfprobe = isCommandAvailable("ffprobe");
        if (hasFfmpeg && hasFfprobe) {
            return null;
        }
        String missing = (!hasFfmpeg && !hasFfprobe)
                ? "ffmpeg and ffprobe"
                : (!hasFfmpeg ? "ffmpeg" : "ffprobe");
        return "Required media engine (" + missing + ") was not found on your system PATH.\n\n"
                + "Media duration probing, waveform generation, transcoding, and video export require FFmpeg.\n"
                + "Install it with your package manager:\n"
                + "  Debian/Ubuntu: sudo apt install ffmpeg\n"
                + "  Fedora:        sudo dnf install ffmpeg\n"
                + "  Arch Linux:    sudo pacman -S ffmpeg";
    }
}
