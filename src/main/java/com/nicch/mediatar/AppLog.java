package com.nicch.mediatar;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Lightweight, zero-dependency application activity logger.
 *
 * <p>Prints concise, human-readable activity lines to the terminal while routing
 * verbose diagnostic lines and full Java stack traces quietly to a rolling log file
 * ({@code $XDG_STATE_HOME/mediatar/mediatar.log} or {@code ~/.local/state/mediatar/mediatar.log}).
 * Pass {@code --debug} or set {@code MEDIATAR_DEBUG=1} to also echo debug details
 * and stack traces to the terminal.
 */
public final class AppLog {

    private static final DateTimeFormatter CONSOLE_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final long MAX_LOG_BYTES = 5L * 1024L * 1024L;
    private static final Object LOCK = new Object();

    private static volatile boolean debugEnabled = false;
    private static volatile Path logFilePath;
    private static volatile boolean initialized = false;

    private AppLog() {
    }

    /**
     * Initializes the logger from CLI arguments and environment variables.
     *
     * @param args command-line arguments passed to {@link App#main(String[])}
     */
    public static void init(String[] args) {
        synchronized (LOCK) {
            if (initialized) {
                return;
            }
            String envDebug = System.getenv("MEDIATAR_DEBUG");
            if ("1".equals(envDebug) || "true".equalsIgnoreCase(envDebug)) {
                debugEnabled = true;
            }
            if (args != null) {
                for (String arg : args) {
                    if ("--debug".equals(arg) || "-d".equals(arg)) {
                        debugEnabled = true;
                        break;
                    }
                }
            }
            logFilePath = resolveLogFilePath();
            rotateIfNeeded(logFilePath);
            initialized = true;
            writeToFile(formatFileLine("INFO", "APP", "=== MMediatar session started ==="));
        }
    }

    public static boolean isDebugEnabled() {
        return debugEnabled;
    }

    public static Path getLogFilePath() {
        ensureInitialized();
        return logFilePath;
    }

    public static void info(String tag, String message) {
        ensureInitialized();
        String cleanTag = normalizeTag(tag);
        String msg = safeMessage(message);
        synchronized (LOCK) {
            System.out.println(formatConsoleLine(cleanTag, msg));
            writeToFile(formatFileLine("INFO", cleanTag, msg));
        }
    }

    public static void warn(String tag, String message) {
        ensureInitialized();
        String cleanTag = normalizeTag(tag);
        String msg = safeMessage(message);
        synchronized (LOCK) {
            System.err.println(formatConsoleLine(cleanTag, "WARN: " + msg));
            writeToFile(formatFileLine("WARN", cleanTag, msg));
        }
    }

    public static void error(String tag, String message, Throwable cause) {
        ensureInitialized();
        String cleanTag = normalizeTag(tag);
        String msg = safeMessage(message);
        String detail = (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank())
                ? msg + " (" + cause.getMessage() + ")"
                : msg;
        synchronized (LOCK) {
            String hint = (logFilePath != null && !debugEnabled)
                    ? " [details: " + logFilePath + "]"
                    : "";
            System.err.println(formatConsoleLine(cleanTag, "ERROR: " + detail + hint));
            writeToFile(formatFileLine("ERROR", cleanTag, detail));
            if (cause != null) {
                String stack = stackTraceToString(cause);
                writeToFile(stack);
                if (debugEnabled) {
                    System.err.print(stack);
                }
            }
        }
    }

    public static void debug(String tag, String message) {
        ensureInitialized();
        String cleanTag = normalizeTag(tag);
        String msg = safeMessage(message);
        synchronized (LOCK) {
            writeToFile(formatFileLine("DEBUG", cleanTag, msg));
            if (debugEnabled) {
                System.out.println(formatConsoleLine(cleanTag, "[debug] " + msg));
            }
        }
    }

    private static void ensureInitialized() {
        if (!initialized) {
            init(null);
        }
    }

    private static String normalizeTag(String tag) {
        String t = (tag == null || tag.isBlank()) ? "APP" : tag.trim().toUpperCase();
        return String.format("%-6s", t);
    }

    private static String safeMessage(String message) {
        return message == null ? "" : message.replace("\r", "").trim();
    }

    private static String formatConsoleLine(String tag, String message) {
        return "[" + LocalTime.now().format(CONSOLE_TIME) + "] [" + tag + "] " + message;
    }

    private static String formatFileLine(String level, String tag, String message) {
        return "[" + LocalDateTime.now().format(FILE_TIME) + "] [" + level + "] [" + tag.trim() + "] " + message;
    }

    private static String stackTraceToString(Throwable cause) {
        StringWriter sw = new StringWriter();
        cause.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    private static Path resolveLogFilePath() {
        try {
            String xdgState = System.getenv("XDG_STATE_HOME");
            Path baseDir;
            if (xdgState != null && !xdgState.isBlank()) {
                baseDir = Paths.get(xdgState, "mediatar");
            } else {
                String home = System.getProperty("user.home", "/tmp");
                baseDir = Paths.get(home, ".local", "state", "mediatar");
            }
            Files.createDirectories(baseDir);
            return baseDir.resolve("mediatar.log");
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void rotateIfNeeded(Path file) {
        if (file == null) {
            return;
        }
        try {
            if (Files.exists(file) && Files.size(file) > MAX_LOG_BYTES) {
                Path backup = file.resolveSibling("mediatar.log.1");
                Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
        }
    }

    private static void writeToFile(String line) {
        if (logFilePath == null) {
            return;
        }
        try (BufferedWriter writer = Files.newBufferedWriter(
                logFilePath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.APPEND)) {
            writer.write(line);
            if (!line.endsWith("\n")) {
                writer.newLine();
            }
        } catch (IOException ignored) {
        }
    }
}
