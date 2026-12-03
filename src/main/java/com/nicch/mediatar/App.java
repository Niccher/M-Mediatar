package com.nicch.mediatar;


import javafx.application.Application;

/**
 * Standard Vanilla Java entry point.
 * This class bypasses JavaFX classpath checks and safely boots the application.
 */
public class App {
    
    public static void main(String[] args) {
        AppLog.init(args);

        String gstPath = System.getenv("GST_PLUGIN_PATH");
        if (gstPath != null && !gstPath.isBlank()) {
            if (System.getProperty("GST_PLUGIN_PATH") == null) {
                System.setProperty("GST_PLUGIN_PATH", gstPath);
            }
            if (System.getProperty("java.library.path") == null || !System.getProperty("java.library.path").contains(gstPath)) {
                String existing = System.getProperty("java.library.path", "");
                System.setProperty("java.library.path", existing.isBlank() ? gstPath : gstPath + java.io.File.pathSeparator + existing);
            }
            AppLog.debug("APP", "Using GStreamer plugin path: " + gstPath);
        }

        AppLog.info("APP", "Starting MMediatar...");

        // Direct vanilla call to launch your Loader class
        Application.launch(MMediatar.class, args);
    }
}

