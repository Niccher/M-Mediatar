package com.nicch.mediatar;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Rich, theme-aware About MMediatar dialog with Overview, System & Diagnostics,
 * and Shortcuts & License tabs.
 */
final class AboutDialog {

    private static final String REPO_URL = "https://github.com/Niccher/M-Mediatar";
    private static final String RELEASES_URL = REPO_URL + "/releases";
    private static final String ISSUES_URL = REPO_URL + "/issues/new";

    private AboutDialog() {
    }

    static void show(Window owner) {
        Stage stage = new Stage();
        MMediatar.applyAppIcons(stage);
        stage.setTitle("About MMediatar");
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.initModality(Modality.APPLICATION_MODAL);

        Palette palette = Palette.forCurrentTheme();
        BuildInfo build = loadBuildInfo();

        BorderPane root = new BorderPane();
        root.setPadding(new Insets(18));
        ThemeManager.applyTheme(root);

        // --- Header ---
        root.setTop(buildHeader(build, palette));

        // --- Tabbed Content ---
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setPadding(new Insets(12, 0, 12, 0));

        Tab overviewTab = new Tab("Overview", wrapScroll(buildOverviewTab(palette)));
        Tab systemTab = new Tab("System & Diagnostics", wrapScroll(buildSystemTab(build, palette)));
        Tab shortcutsTab = new Tab("Shortcuts & License", wrapScroll(buildShortcutsLicenseTab(palette)));

        tabs.getTabs().addAll(overviewTab, systemTab, shortcutsTab);
        root.setCenter(tabs);

        // --- Footer ---
        HBox footer = new HBox();
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(8, 0, 0, 0));

        Button btnClose = new Button("Close");
        btnClose.setFont(Font.font("System", FontWeight.BOLD, 13));
        btnClose.setStyle("-fx-background-color: " + palette.accent + "; -fx-text-fill: " + palette.accentText
                + "; -fx-cursor: hand; -fx-padding: 7 22 7 22; -fx-background-radius: 5;");
        btnClose.setOnAction(e -> stage.close());
        footer.getChildren().add(btnClose);
        root.setBottom(footer);

        Scene scene = new Scene(root, 600, 520);
        stage.setScene(scene);
        stage.setMinWidth(540);
        stage.setMinHeight(460);
        stage.showAndWait();
    }

    private static VBox buildHeader(BuildInfo build, Palette palette) {
        VBox header = new VBox(5);
        header.setAlignment(Pos.CENTER);

        String iconRes = AboutDialog.class.getResource("/com/nicch/mediatar/icon_64.png") != null
                ? "/com/nicch/mediatar/icon_64.png"
                : "/com/nicch/mediatar/icon.png";
        try (InputStream is = AboutDialog.class.getResourceAsStream(iconRes)) {
            if (is != null) {
                ImageView logoView = new ImageView(new Image(is));
                logoView.setFitWidth(56);
                logoView.setFitHeight(56);
                logoView.setPreserveRatio(true);
                header.getChildren().add(logoView);
            }
        } catch (Exception ignored) {
        }

        Label title = new Label("MMediatar");
        title.setFont(Font.font("System", FontWeight.BOLD, 24));
        title.setStyle("-fx-text-fill: " + palette.textPrimary + ";");

        StringBuilder sub = new StringBuilder("Version ").append(build.version);
        if (!build.buildDate.isBlank() || !build.gitCommit.isBlank()) {
            sub.append("  •  ");
            if (!build.buildDate.isBlank()) {
                sub.append(build.buildDate);
            }
            if (!build.gitCommit.isBlank()) {
                if (!build.buildDate.isBlank()) sub.append(" (");
                sub.append(build.gitCommit);
                if (!build.buildDate.isBlank()) sub.append(")");
            }
        }
        Label subtitle = new Label(sub.toString());
        subtitle.setFont(Font.font("System", 12));
        subtitle.setStyle("-fx-text-fill: " + palette.textMuted + ";");

        header.getChildren().addAll(title, subtitle);
        return header;
    }

    private static VBox buildOverviewTab(Palette palette) {
        VBox container = new VBox(12);
        container.setPadding(new Insets(12));

        VBox aboutCard = createCard(palette);
        aboutCard.getChildren().addAll(
                sectionTitle("About MMediatar", palette.accent),
                bodyLabel(
                        "MMediatar is a lightweight, multi-track non-linear desktop video editor for Linux built with JavaFX and FFmpeg. "
                                + "Arrange video, audio, and text clips on a 5-track timeline, preview edits in real time, and export compositions natively.",
                        palette)
        );

        VBox featuresCard = createCard(palette);
        featuresCard.getChildren().add(sectionTitle("Core Capabilities", palette.accentAlt));
        String[] features = {
            "• 5-Track Timeline: Text overlay, V1 main video, V2 picture-in-picture, and A1/A2 audio tracks.",
            "• Real-Time Preview: JavaFX MediaView playback, 16-band live VU meter, and audio waveform rendering.",
            "• Multi-Pass FFmpeg Export: Configurable resolution, framerate, codecs, and video/audio containers.",
            "• Secure Project Format (v2.0): XML .mediatar projects encrypted with AES-256-GCM (v1 read fallback)."
        };
        for (String feat : features) {
            featuresCard.getChildren().add(bodyLabel(feat, palette));
        }

        VBox linksCard = createCard(palette);
        linksCard.getChildren().add(sectionTitle("Project Links", palette.accent));
        HBox linkRow = new HBox(16);
        linkRow.setAlignment(Pos.CENTER_LEFT);
        linkRow.getChildren().addAll(
                createLink("GitHub Repository", REPO_URL, palette),
                createLink("Releases & Downloads", RELEASES_URL, palette),
                createLink("Report a Bug", ISSUES_URL, palette)
        );
        linksCard.getChildren().add(linkRow);

        container.getChildren().addAll(aboutCard, featuresCard, linksCard);
        return container;
    }

    private static VBox buildSystemTab(BuildInfo build, Palette palette) {
        VBox container = new VBox(12);
        container.setPadding(new Insets(12));

        boolean hasFfmpeg = PlatformUtils.isCommandAvailable("ffmpeg");
        String ffmpegVer = hasFfmpeg ? PlatformUtils.detectFfmpegVersion() : null;
        boolean hasFfprobe = PlatformUtils.isCommandAvailable("ffprobe");
        String gstPath = resolveGStreamerPath();
        boolean hasGst = gstPath != null && new File(gstPath).isDirectory();
        String fileManager = PlatformUtils.detectFileManager();
        boolean hasFm = fileManager != null && !fileManager.isBlank();

        // --- Dependencies card ---
        VBox depCard = createCard(palette);
        depCard.getChildren().add(sectionTitle("Native Dependencies", palette.accentAlt));
        depCard.getChildren().addAll(
                bodyLabel((hasFfmpeg ? "✔" : "❌") + " FFmpeg"
                        + (ffmpegVer != null ? " (" + ffmpegVer + ")" : "")
                        + " — transcoding, waveforms, and video export", palette),
                bodyLabel((hasFfprobe ? "✔" : "❌") + " FFprobe — stream inspection and duration metadata", palette),
                bodyLabel((hasGst ? "✔" : "⚠") + " GStreamer 1.0 — "
                        + (hasGst ? gstPath : "plugin path not detected"), palette),
                bodyLabel((hasFm ? "✔" : "❌") + " File Manager (" + (hasFm ? fileManager : "none")
                        + ") — native folder & file reveal", palette)
        );

        // --- Runtime & Paths card ---
        String osInfo = System.getProperty("os.name", "Linux") + " "
                + System.getProperty("os.version", "") + " (" + System.getProperty("os.arch", "") + ")";
        String sessionType = System.getenv("XDG_SESSION_TYPE");
        if (sessionType == null || sessionType.isBlank()) {
            sessionType = System.getenv("WAYLAND_DISPLAY") != null ? "wayland" : "x11";
        }
        String javaVer = System.getProperty("java.version", "unknown");
        String jfxVer = System.getProperty("javafx.runtime.version", "22.0.1");
        File projDir = WorkspaceStorage.getProjectsDirectory();
        File expDir = WorkspaceStorage.getExportDirectory();
        Path logPath = AppLog.getLogFilePath();

        VBox envCard = createCard(palette);
        envCard.getChildren().add(sectionTitle("Runtime & Workspace Paths", palette.accent));
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(5);
        addInfoRow(grid, 0, "Operating System:", osInfo, palette);
        addInfoRow(grid, 1, "Display Session:", sessionType, palette);
        addInfoRow(grid, 2, "Java / JavaFX:", javaVer + " / " + jfxVer, palette);
        addInfoRow(grid, 3, "Projects Folder:", projDir != null ? projDir.getAbsolutePath() : "N/A", palette);
        addInfoRow(grid, 4, "Exports Folder:", expDir != null ? expDir.getAbsolutePath() : "N/A", palette);
        addInfoRow(grid, 5, "Activity Log:", logPath != null ? logPath.toString() : "N/A", palette);
        envCard.getChildren().add(grid);

        // --- Diagnostic action buttons ---
        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_LEFT);

        Button btnOpenLogs = new Button("Open Log Folder");
        btnOpenLogs.setStyle("-fx-cursor: hand; -fx-padding: 6 14 6 14;");
        btnOpenLogs.setOnAction(e -> {
            if (logPath != null) {
                try {
                    PlatformUtils.openInFileManager(logPath.toFile());
                } catch (Exception ex) {
                    AppLog.warn("UI", "Could not open log folder: " + ex.getMessage());
                }
            }
        });

        String diagnosticReport = String.join("\n",
                "MMediatar: v" + build.version + (build.gitCommit.isBlank() ? "" : " (" + build.gitCommit + ")"),
                "OS: " + osInfo + " [" + sessionType + "]",
                "Java / JavaFX: " + javaVer + " / " + jfxVer,
                "FFmpeg: " + (hasFfmpeg ? (ffmpegVer != null ? ffmpegVer : "available") : "missing")
                        + " | FFprobe: " + (hasFfprobe ? "available" : "missing"),
                "GStreamer: " + (hasGst ? gstPath : "not detected"),
                "Log File: " + (logPath != null ? logPath.toString() : "N/A")
        );

        Button btnCopyDiag = new Button("Copy System Info");
        btnCopyDiag.setStyle("-fx-cursor: hand; -fx-padding: 6 14 6 14;");
        btnCopyDiag.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(diagnosticReport);
            Clipboard.getSystemClipboard().setContent(content);
            btnCopyDiag.setText("Copied ✔");
        });

        actions.getChildren().addAll(btnOpenLogs, btnCopyDiag);
        container.getChildren().addAll(depCard, envCard, actions);
        return container;
    }

    private static VBox buildShortcutsLicenseTab(Palette palette) {
        VBox container = new VBox(12);
        container.setPadding(new Insets(12));

        VBox shortcutsCard = createCard(palette);
        shortcutsCard.getChildren().add(sectionTitle("Keyboard Shortcuts", palette.accent));
        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(6);
        String[][] shortcuts = {
            {"Space", "Play / Pause timeline preview"},
            {"V", "Select / Move tool"},
            {"C", "Blade / Razor clip split tool"},
            {"Delete / Backspace", "Remove selected timeline clip"},
            {"Ctrl + E", "Open Export Video dialog"},
            {"Ctrl + Z / Ctrl + Y", "Undo / Redo timeline edits"}
        };
        for (int i = 0; i < shortcuts.length; i++) {
            Label key = new Label(shortcuts[i][0]);
            key.setFont(Font.font("Monospaced", FontWeight.BOLD, 12));
            key.setStyle("-fx-text-fill: " + palette.accent + ";");
            Label desc = bodyLabel(shortcuts[i][1], palette);
            grid.add(key, 0, i);
            grid.add(desc, 1, i);
        }
        shortcutsCard.getChildren().add(grid);

        VBox licenseCard = createCard(palette);
        licenseCard.getChildren().addAll(
                sectionTitle("License & Attributions", palette.accentAlt),
                bodyLabel("Licensed under the MIT License — Copyright © 2026 Niccher.", palette),
                bodyLabel("Powered by OpenJFX (JavaFX), FFmpeg, and GStreamer 1.0.", palette)
        );

        container.getChildren().addAll(shortcutsCard, licenseCard);
        return container;
    }

    private static ScrollPane wrapScroll(VBox content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return scroll;
    }

    private static VBox createCard(Palette palette) {
        VBox box = new VBox(6);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: " + palette.cardBg
                + "; -fx-border-color: " + palette.border
                + "; -fx-border-width: 1; -fx-border-radius: 6; -fx-background-radius: 6;");
        return box;
    }

    private static Label sectionTitle(String text, String color) {
        Label label = new Label(text);
        label.setFont(Font.font("System", FontWeight.BOLD, 13));
        label.setStyle("-fx-text-fill: " + color + ";");
        return label;
    }

    private static Label bodyLabel(String text, Palette palette) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setFont(Font.font("System", 12));
        label.setStyle("-fx-text-fill: " + palette.textPrimary + ";");
        return label;
    }

    private static Hyperlink createLink(String text, String url, Palette palette) {
        Hyperlink link = new Hyperlink(text);
        link.setStyle("-fx-text-fill: " + palette.accent + "; -fx-border-color: transparent;");
        link.setOnAction(e -> PlatformUtils.openUrl(url));
        return link;
    }

    private static void addInfoRow(GridPane grid, int row, String label, String value, Palette palette) {
        Label k = new Label(label);
        k.setFont(Font.font("System", FontWeight.BOLD, 11.5));
        k.setStyle("-fx-text-fill: " + palette.textMuted + ";");
        Label v = new Label(value);
        v.setFont(Font.font("Monospaced", 11.5));
        v.setStyle("-fx-text-fill: " + palette.textPrimary + ";");
        v.setWrapText(true);
        grid.add(k, 0, row);
        grid.add(v, 1, row);
    }

    private static String resolveGStreamerPath() {
        String prop = System.getProperty("GST_PLUGIN_PATH");
        if (prop != null && !prop.isBlank()) return prop;
        String env = System.getenv("GST_PLUGIN_PATH");
        if (env != null && !env.isBlank()) return env;
        String[] candidates = {
            "/usr/lib/x86_64-linux-gnu/gstreamer-1.0",
            "/usr/lib64/gstreamer-1.0",
            "/usr/lib/gstreamer-1.0",
            "/usr/lib/aarch64-linux-gnu/gstreamer-1.0"
        };
        for (String c : candidates) {
            if (new File(c).isDirectory()) return c;
        }
        return null;
    }

    private static BuildInfo loadBuildInfo() {
        Properties props = new Properties();
        try (InputStream is = AboutDialog.class.getResourceAsStream("/com/nicch/mediatar/build.properties")) {
            if (is != null) {
                props.load(is);
            }
        } catch (Exception ignored) {
        }
        String version = System.getProperty("jpackage.app-version");
        if (version == null || version.isBlank()) {
            version = props.getProperty("app.version");
        }
        if (version == null || version.isBlank()) {
            version = AboutDialog.class.getPackage().getImplementationVersion();
        }
        if (version == null || version.isBlank()) {
            version = "1.0.1";
        }
        String buildDate = props.getProperty("build.date", "");
        String gitCommit = props.getProperty("git.commit", "");
        return new BuildInfo(version, buildDate, gitCommit);
    }

    private static final class BuildInfo {
        final String version;
        final String buildDate;
        final String gitCommit;

        BuildInfo(String version, String buildDate, String gitCommit) {
            this.version = version;
            this.buildDate = buildDate;
            this.gitCommit = gitCommit;
        }
    }

    private static final class Palette {
        final String cardBg;
        final String border;
        final String textPrimary;
        final String textMuted;
        final String accent;
        final String accentAlt;
        final String accentText;

        Palette(String cardBg, String border, String textPrimary, String textMuted,
                String accent, String accentAlt, String accentText) {
            this.cardBg = cardBg;
            this.border = border;
            this.textPrimary = textPrimary;
            this.textMuted = textMuted;
            this.accent = accent;
            this.accentAlt = accentAlt;
            this.accentText = accentText;
        }

        static Palette forCurrentTheme() {
            switch (ThemeManager.getCurrentTheme()) {
                case SOLARIZED:
                    return new Palette("#eee8d5", "#93a1a1", "#073642", "#586e75", "#2aa198", "#859900", "#fdf6e3");
                case LIGHT:
                    return new Palette("#ffffff", "#cbd5e1", "#0f172a", "#475569", "#0284c7", "#16a34a", "#ffffff");
                case DARK:
                default:
                    return new Palette("#24292e", "#3b424c", "#f0f6fc", "#9ca3af", "#38bdf8", "#4ade80", "#0f172a");
            }
        }
    }
}
