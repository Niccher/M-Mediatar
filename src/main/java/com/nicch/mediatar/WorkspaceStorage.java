package com.nicch.mediatar;

import java.io.File;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.CodeSource;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.prefs.Preferences;

/**
 * Manages default directories for projects, rendered video exports, and media imports,
 * and persists user settings across application restarts.
 */
public class WorkspaceStorage {

    private static final String PREF_THEME = "ui_theme";
    private static final String PREF_PROJECTS_DIR = "projects_directory";
    private static final String PREF_EXPORT_DIR = "export_directory";
    private static final String PREF_IMPORT_DIR = "last_import_directory";
    private static final String PREF_PROJECT_KEY = "project_encryption_key";
    private static final String ENV_PROJECT_KEY = "MEDIATAR_PROJECT_KEY";
    private static final String KEY_FILENAME = "project.key";
    private static final int PROJECT_KEY_BYTES = 32; // 256-bit AES key

    private static final Preferences prefs = Preferences.userNodeForPackage(MMediatar.class);

    /** Initializes default directories on startup, creating them if they do not exist. */
    public static void initDefaults() {
        getProjectsDirectory();
        getExportDirectory();
    }

    /**
     * Returns the default projects directory (~/Documents/MMediatar/Projects),
     * creating it if necessary.
     */
    public static File getProjectsDirectory() {
        String saved = prefs.get(PREF_PROJECTS_DIR, null);
        if (saved != null) {
            File dir = new File(saved);
            if (dir.isDirectory() || (!dir.exists() && dir.mkdirs())) {
                return dir;
            }
        }

        String userHome = System.getProperty("user.home");
        File docs = new File(userHome, "Documents");
        File target = docs.isDirectory()
                ? new File(docs, "MMediatar" + File.separator + "Projects")
                : new File(userHome, "MMediatar" + File.separator + "Projects");

        if (!target.exists()) {
            target.mkdirs();
        }
        return target;
    }

    public static void setProjectsDirectory(File dir) {
        if (dir != null && dir.isDirectory()) {
            prefs.put(PREF_PROJECTS_DIR, dir.getAbsolutePath());
        }
    }

    /**
     * Returns the default export directory (~/Videos/MMediatar/Exports),
     * creating it if necessary.
     */
    public static File getExportDirectory() {
        String saved = prefs.get(PREF_EXPORT_DIR, null);
        if (saved != null) {
            File dir = new File(saved);
            if (dir.isDirectory() || (!dir.exists() && dir.mkdirs())) {
                return dir;
            }
        }

        String userHome = System.getProperty("user.home");
        File videos = new File(userHome, "Videos");
        File target = videos.isDirectory()
                ? new File(videos, "MMediatar" + File.separator + "Exports")
                : new File(userHome, "MMediatar" + File.separator + "Exports");

        if (!target.exists()) {
            target.mkdirs();
        }
        return target;
    }

    public static void setExportDirectory(File dir) {
        if (dir != null && dir.isDirectory()) {
            prefs.put(PREF_EXPORT_DIR, dir.getAbsolutePath());
        }
    }

    /** Returns the last directory from which media was imported. */
    public static File getLastImportDirectory() {
        String saved = prefs.get(PREF_IMPORT_DIR, null);
        if (saved != null) {
            File dir = new File(saved);
            if (dir.isDirectory()) {
                return dir;
            }
        }

        String userHome = System.getProperty("user.home");
        File videos = new File(userHome, "Videos");
        if (videos.isDirectory()) return videos;
        return new File(userHome);
    }

    public static void setLastImportDirectory(File dir) {
        if (dir != null && dir.isDirectory()) {
            prefs.put(PREF_IMPORT_DIR, dir.getAbsolutePath());
        }
    }

    /** Returns the persisted theme name or default (SOLARIZED). */
    public static String getSavedTheme() {
        return prefs.get(PREF_THEME, "SOLARIZED");
    }

    public static void saveTheme(String themeName) {
        if (themeName != null) {
            prefs.put(PREF_THEME, themeName);
        }
    }

    /**
     * Returns the per-user 256-bit AES key used for authenticated project encryption.
     *
     * Resolution and self-healing order:
     * 0. {@code MEDIATAR_PROJECT_KEY} env var override (valid 32-byte Base64; does not mutate local stores)
     * 1. App config directory ({@code <app-dir>/config/project.key}, if writable)
     * 2. XDG config directory ({@code ${XDG_CONFIG_HOME:-$HOME/.config}/mediatar/project.key}, 0600)
     * 3. XDG data directory ({@code ${XDG_DATA_HOME:-$HOME/.local/share}/mediatar/project.key}, 0600)
     * 4. Java {@link Preferences} ({@code ~/.java/.userPrefs/...})
     *
     * If a valid key is found in any local store, it is automatically mirrored into all
     * missing writable stores. Only if all 4 stores are empty is a new random key generated.
     */
    public static synchronized byte[] getOrCreateProjectKey() {
        byte[] envKey = decodeValidKey(System.getenv(ENV_PROJECT_KEY));
        if (envKey != null) {
            return envKey;
        }

        List<Path> fileStores = resolveKeyFileStores();
        byte[] foundKey = null;

        for (Path store : fileStores) {
            foundKey = readKeyFile(store);
            if (foundKey != null) {
                break;
            }
        }
        if (foundKey == null) {
            foundKey = decodeValidKey(prefs.get(PREF_PROJECT_KEY, null));
        }

        if (foundKey == null) {
            foundKey = new byte[PROJECT_KEY_BYTES];
            new SecureRandom().nextBytes(foundKey);
        }

        // Self-heal / mirror across all writable local stores
        String encoded = Base64.getEncoder().encodeToString(foundKey);
        for (Path store : fileStores) {
            if (readKeyFile(store) == null) {
                writeKeyFile(store, encoded);
            }
        }
        if (decodeValidKey(prefs.get(PREF_PROJECT_KEY, null)) == null) {
            prefs.put(PREF_PROJECT_KEY, encoded);
            try {
                prefs.flush();
            } catch (Exception ignored) {
                // File stores above already provide durable persistence if Preferences cannot lock.
            }
        }
        return foundKey;
    }

    static List<Path> resolveKeyFileStores() {
        List<Path> stores = new ArrayList<>();
        // Store 1: App config directory where the app resides (skipped if jrt:/ or read-only)
        Path appDir = resolveAppBaseDirectory();
        if (appDir != null) {
            stores.add(appDir.resolve("config").resolve(KEY_FILENAME));
        }
        // Store 2: XDG config directory (~/.config/mediatar/project.key)
        String userHome = System.getProperty("user.home", "");
        String xdgConfig = System.getenv("XDG_CONFIG_HOME");
        Path configBase = (xdgConfig != null && !xdgConfig.trim().isEmpty())
                ? Paths.get(xdgConfig.trim())
                : Paths.get(userHome, ".config");
        stores.add(configBase.resolve("mediatar").resolve(KEY_FILENAME));

        // Store 3: XDG data directory (~/.local/share/mediatar/project.key)
        String xdgData = System.getenv("XDG_DATA_HOME");
        Path dataBase = (xdgData != null && !xdgData.trim().isEmpty())
                ? Paths.get(xdgData.trim())
                : Paths.get(userHome, ".local", "share");
        stores.add(dataBase.resolve("mediatar").resolve(KEY_FILENAME));
        return stores;
    }

    private static Path resolveAppBaseDirectory() {
        try {
            CodeSource cs = WorkspaceStorage.class.getProtectionDomain().getCodeSource();
            if (cs == null || cs.getLocation() == null) {
                return null;
            }
            URI uri = cs.getLocation().toURI();
            if (!"file".equalsIgnoreCase(uri.getScheme())) {
                return null;
            }
            Path location = Paths.get(uri).toAbsolutePath().normalize();
            return Files.isDirectory(location) ? location : location.getParent();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] decodeValidKey(String encoded) {
        if (encoded == null || encoded.trim().isEmpty()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(encoded.trim());
            return decoded.length == PROJECT_KEY_BYTES ? decoded : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static byte[] readKeyFile(Path keyFile) {
        if (keyFile == null || !Files.isRegularFile(keyFile)) {
            return null;
        }
        try {
            String content = Files.readString(keyFile, StandardCharsets.UTF_8);
            return decodeValidKey(content);
        } catch (Exception ignored) {
            return null;
        }
    }

    static boolean writeKeyFile(Path keyFile, String encodedKey) {
        if (keyFile == null || encodedKey == null) {
            return false;
        }
        try {
            Path parent = keyFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(keyFile, encodedKey + "\n", StandardCharsets.UTF_8);
            try {
                Set<PosixFilePermission> ownerOnly = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
                );
                Files.setPosixFilePermissions(keyFile, ownerOnly);
            } catch (UnsupportedOperationException ignored) {
                // Non-POSIX filesystem
            }
            return true;
        } catch (Exception ignored) {
            // Read-only app install directory (e.g. /opt/mediatar) is expected and skipped safely.
            return false;
        }
    }
}
