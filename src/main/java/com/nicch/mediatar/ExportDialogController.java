package com.nicch.mediatar;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * FXML controller for the Advanced Export dialog ({@code export_dialog.fxml}).
 * Validates output filenames and codec settings, streams live FFmpeg logs to the
 * console pane, and supports cancelling active renders via {@link Exporter.ExportHandle}.
 */
public class ExportDialogController {

    @FXML private BorderPane rootPane;
    @FXML private ComboBox<String> cbResolution;
    @FXML private ComboBox<Integer> cbFramerate;
    @FXML private ComboBox<String> cbBitrate;
    @FXML private ComboBox<String> cbVideoCodec;
    @FXML private ComboBox<String> cbAudioCodec;
    @FXML private ComboBox<String> cbAudioBitrate;
    @FXML private ComboBox<String> cbFormat;
    @FXML private TextField txtFilename;
    @FXML private TextField txtDestDir;
    @FXML private TextArea terminalOutput;
    @FXML private Label lblRenderTime;
    @FXML private Button btnRender;
    @FXML private Button btnClose;
    @FXML private Button btnOpenFolder;

    private List<MainWorkhorse.TimelineTrack> tracks;
    private File selectedDirectory;
    private File lastRenderedFile;
    private MainWorkhorse mainWorkhorse;
    private Exporter.ExportHandle activeExportHandle;

    public void setMainWorkhorse(MainWorkhorse mainWorkhorse) {
        this.mainWorkhorse = mainWorkhorse;
    }

    @FXML
    public void initialize() {
        cbResolution.setItems(FXCollections.observableArrayList(
            "7680x4320 (8K)", "3840x2160 (4K UHD)", "2560x1440 (2K QHD)",
            "1920x1080 (Full HD)", "1280x720 (HD Ready)", "854x480 (SD)",
            "640x360 (360p)", "426x240 (240p)"
        ));
        cbResolution.setValue("1920x1080 (Full HD)");

        cbFramerate.setItems(FXCollections.observableArrayList(24, 25, 30, 50, 60, 120));
        cbFramerate.setValue(30);

        cbBitrate.setItems(FXCollections.observableArrayList(
            "500k", "1000k", "2000k", "3000k", "5000k", "8000k", "10000k", "15000k", "20000k", "50000k"
        ));
        cbBitrate.setValue("5000k");

        cbVideoCodec.setItems(FXCollections.observableArrayList("libx264", "libx265", "vp9", "mpeg4"));
        cbVideoCodec.setValue("libx264");

        cbAudioCodec.setItems(FXCollections.observableArrayList("aac", "mp3", "flac", "libvorbis", "libopus", "pcm_s16le", "copy"));
        cbAudioCodec.setValue("aac");

        cbAudioBitrate.setItems(FXCollections.observableArrayList("64k", "96k", "128k", "192k", "256k", "320k"));
        cbAudioBitrate.setValue("192k");

        cbFormat.setItems(FXCollections.observableArrayList(
            ".mp4", ".mkv", ".webm", ".avi", ".mov", ".3gp", ".mp3", ".aac", ".m4a", ".flac", ".ogg"
        ));
        cbFormat.setValue(".mp4");

        // When format changes to audio-only, disable video settings and auto-select correct audio codec
        cbFormat.valueProperty().addListener((obs, oldVal, newVal) -> {
            boolean audioOnly = isAudioOnlyExt(newVal);
            cbResolution.setDisable(audioOnly);
            cbFramerate.setDisable(audioOnly);
            cbBitrate.setDisable(audioOnly);
            cbVideoCodec.setDisable(audioOnly);

            // Force compatible codecs for strict containers
            if (".mp3".equals(newVal)) {
                cbAudioCodec.setValue("mp3");
            } else if (".flac".equals(newVal)) {
                cbAudioCodec.setValue("flac");
            } else if (".ogg".equals(newVal)) {
                cbAudioCodec.setValue("libvorbis");
            } else if (".m4a".equals(newVal) || ".aac".equals(newVal)) {
                cbAudioCodec.setValue("aac");
            } else if (".webm".equals(newVal)) {
                cbVideoCodec.setValue("vp9");
                cbAudioCodec.setValue("libopus");
            } else if (".mp4".equals(newVal) || ".mov".equals(newVal) || ".3gp".equals(newVal)) {
                if ("vp9".equals(cbVideoCodec.getValue())) {
                    cbVideoCodec.setValue("libx264");
                }
                if ("libvorbis".equals(cbAudioCodec.getValue()) || "libopus".equals(cbAudioCodec.getValue())) {
                    cbAudioCodec.setValue("aac");
                }
            }
        });

        // Initialize default export directory from persistent storage
        selectedDirectory = WorkspaceStorage.getExportDirectory();
        if (txtDestDir != null && selectedDirectory != null) {
            txtDestDir.setText(selectedDirectory.getAbsolutePath());
        }

        // Apply the current global theme to this dialog
        ThemeManager.applyTheme(rootPane);
    }

    public BorderPane getRootPane() {
        return rootPane;
    }

    public void setTracks(List<MainWorkhorse.TimelineTrack> tracks) {
        this.tracks = tracks;
        
        // Auto-select audio format if the timeline only contains audio clips
        if (tracks != null && !tracks.isEmpty()) {
            boolean hasVideo = tracks.stream()
                .filter(t -> t.getType() == MainWorkhorse.TrackType.VIDEO)
                .anyMatch(t -> !t.getClips().isEmpty());
            boolean hasAudio = tracks.stream()
                .filter(t -> t.getType() == MainWorkhorse.TrackType.AUDIO)
                .anyMatch(t -> !t.getClips().isEmpty());
            
            if (!hasVideo && hasAudio) {
                cbFormat.setValue(".mp3");
            }
        }
    }

    @FXML
    private void browseDirectory() {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Select Destination Directory");
        if (selectedDirectory != null && selectedDirectory.exists()) {
            dc.setInitialDirectory(selectedDirectory);
        }
        File dir = dc.showDialog(txtDestDir.getScene().getWindow());
        if (dir != null) {
            selectedDirectory = dir;
            txtDestDir.setText(dir.getAbsolutePath());
            WorkspaceStorage.setExportDirectory(dir);
        }
    }

    @FXML
    private void closeDialog() {
        if (activeExportHandle != null && !activeExportHandle.isCancelled()) {
            activeExportHandle.cancel();
            appendLog("\n⚠ Cancellation requested by user...");
            btnClose.setDisable(true);
            return;
        }
        ((Stage) btnClose.getScene().getWindow()).close();
    }

    @FXML
    private void openOutputFolder() {
        if (lastRenderedFile != null && lastRenderedFile.getParentFile().exists()) {
            openInFileManager(lastRenderedFile);
        }
    }

    /**
     * Resolves and validates an output filename strictly inside {@code baseDir},
     * rejecting path separators, parent directory traversal segments, and control characters.
     */
    static File resolveSafeDestinationFile(File baseDir, String rawFilename, String ext) {
        if (baseDir == null) {
            throw new IllegalArgumentException("Destination directory must not be null.");
        }
        if (ext == null || ext.trim().isEmpty()) {
            throw new IllegalArgumentException("Container format must be selected.");
        }
        String filename = rawFilename == null ? "" : rawFilename.trim();
        if (filename.isEmpty()) {
            filename = "Final_Render";
        }
        if (filename.contains("/") || filename.contains("\\")) {
            throw new IllegalArgumentException("Filename must not contain path separators: " + filename);
        }
        if (".".equals(filename) || "..".equals(filename)) {
            throw new IllegalArgumentException("Invalid output filename: " + filename);
        }
        for (int i = 0; i < filename.length(); i++) {
            if (filename.charAt(i) < 0x20 || filename.charAt(i) == 0x7F) {
                throw new IllegalArgumentException("Filename contains invalid control characters.");
            }
        }
        String extLower = ext.toLowerCase(Locale.ROOT);
        if (filename.toLowerCase(Locale.ROOT).endsWith(extLower)) {
            filename = filename.substring(0, filename.length() - ext.length());
        }
        if (filename.isEmpty() || ".".equals(filename) || "..".equals(filename)) {
            throw new IllegalArgumentException("Invalid output filename.");
        }
        Path basePath = baseDir.toPath().toAbsolutePath().normalize();
        Path resolved = basePath.resolve(filename + ext).normalize();
        if (!resolved.startsWith(basePath) || !basePath.equals(resolved.getParent())) {
            throw new IllegalArgumentException("Output path escapes selected directory.");
        }
        return resolved.toFile();
    }

    @FXML
    private void startRender() {
        String missingTools = PlatformUtils.getMissingMediaToolsMessage();
        if (missingTools != null) {
            showAlert("FFmpeg Not Installed", missingTools);
            return;
        }
        if (selectedDirectory == null || !selectedDirectory.isDirectory()) {
            showAlert("Error", "Please select a valid destination directory first.");
            return;
        }

        String ext = cbFormat.getValue();
        File destFile;
        try {
            destFile = resolveSafeDestinationFile(selectedDirectory, txtFilename.getText(), ext);
        } catch (IllegalArgumentException e) {
            showAlert("Invalid Filename", e.getMessage());
            return;
        }

        String videoBitrate = cbBitrate.getValue() == null ? "5000k" : cbBitrate.getValue().trim();
        if (videoBitrate.matches("\\d+")) videoBitrate += "k";

        String audioBitrate = cbAudioBitrate.getValue() == null ? "192k" : cbAudioBitrate.getValue().trim();
        if (audioBitrate.matches("\\d+")) audioBitrate += "k";

        // Parse resolution string to actual pixels
        String resFull = cbResolution.getValue();
        String resolution = (resFull != null && resFull.contains(" ")) ? resFull.split(" ")[0] : resFull;
        Integer fpsObj = cbFramerate.getValue();
        int framerate = fpsObj != null ? fpsObj : 30;

        // Validate configuration before prompting for overwrite or mutating UI state
        ExportConfig previewValidation = new ExportConfig(
            resolution, framerate, videoBitrate, audioBitrate,
            cbVideoCodec.getValue(), cbAudioCodec.getValue(), ext, destFile, null
        );
        try {
            previewValidation.validate();
        } catch (IllegalArgumentException e) {
            showAlert("Invalid Export Settings", e.getMessage());
            return;
        }

        if (destFile.exists()) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "File already exists. Overwrite?", ButtonType.YES, ButtonType.NO);
            ThemeManager.applyTheme(alert);
            alert.showAndWait();
            if (alert.getResult() != ButtonType.YES) return;
        }

        btnRender.setDisable(true);
        btnClose.setDisable(false);
        btnClose.setText("Cancel Render");
        btnOpenFolder.setVisible(false);
        terminalOutput.clear();
        lblRenderTime.setStyle("-fx-font-weight: bold; -fx-text-fill: #2ecc71;");
        lblRenderTime.setText("Rendering...");
        
        if (mainWorkhorse != null) {
            mainWorkhorse.setRenderStatus(true, false);
            ((Stage) rootPane.getScene().getWindow()).hide();
        }

        appendLog("══════════════ MEDIATAR RENDER ENGINE ══════════════");
        appendLog("Destination  : " + destFile.getAbsolutePath());
        appendLog("Resolution   : " + resolution + " @ " + framerate + "fps");
        appendLog("Video Codec  : " + cbVideoCodec.getValue() + " | Bitrate: " + videoBitrate);
        appendLog("Audio Codec  : " + cbAudioCodec.getValue() + " | Bitrate: " + audioBitrate);
        appendLog("Container    : " + ext);
        appendLog("════════════════════════════════════════════════════\n");

        lastRenderedFile = destFile;
        long startTime = System.currentTimeMillis();

        ExportConfig config = new ExportConfig(
            resolution,
            framerate,
            videoBitrate,
            audioBitrate,
            cbVideoCodec.getValue(),
            cbAudioCodec.getValue(),
            ext,
            destFile,
            new ExportConfig.LogCallback() {
                @Override public void onLog(String message) { appendLog(message); }
                @Override public void onComplete(boolean success, File outputFile) {
                    Platform.runLater(() -> {
                        boolean wasCancelled = activeExportHandle != null && activeExportHandle.isCancelled();
                        activeExportHandle = null;
                        btnRender.setDisable(false);
                        btnClose.setDisable(false);
                        btnClose.setText("Cancel");
                        if (mainWorkhorse != null) mainWorkhorse.setRenderStatus(false, success);
                        if (success) {
                            long durationSec = (System.currentTimeMillis() - startTime) / 1000;
                            lblRenderTime.setText(String.format("⏱ Completed in %ds", durationSec));
                            appendLog("\n✅ EXPORT COMPLETED SUCCESSFULLY.");
                            btnOpenFolder.setVisible(true);
                            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                                "Render completed!\n" + outputFile.getAbsolutePath() + "\n\nOpen output folder now?",
                                ButtonType.YES, ButtonType.NO);
                            a.setTitle("Export Complete");
                            ThemeManager.applyTheme(a);
                            a.showAndWait();
                            if (a.getResult() == ButtonType.YES) openInFileManager(outputFile);
                        } else if (wasCancelled) {
                            lblRenderTime.setText("⚠ Cancelled");
                            lblRenderTime.setStyle("-fx-font-weight: bold; -fx-text-fill: #e67e22;");
                            appendLog("\n⚠ EXPORT CANCELLED.");
                        } else {
                            lblRenderTime.setText("❌ Failed");
                            lblRenderTime.setStyle("-fx-font-weight: bold; -fx-text-fill: #e74c3c;");
                            appendLog("\n❌ EXPORT FAILED. Check the log above for errors.");
                            showAlert("Export Failed", "Render failed. Check the terminal output.");
                        }
                    });
                }
            }
        );

        activeExportHandle = Exporter.exportTimeline(tracks, config);
    }

    private void appendLog(String msg) {
        Platform.runLater(() -> terminalOutput.appendText(msg + "\n"));
    }

    private boolean isAudioOnlyExt(String ext) {
        if (ext == null) return false;
        String e = ext.toLowerCase();
        return e.endsWith(".mp3") || e.endsWith(".aac") || e.endsWith(".m4a") || e.endsWith(".flac") || e.endsWith(".ogg");
    }

    private void openInFileManager(File file) {
        if (file == null) return;
        try {
            PlatformUtils.openInFileManager(file);
        } catch (Exception e) {
            showAlert("Error", "Could not open file manager: " + e.getMessage());
        }
    }

    private void showAlert(String title, String msg) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        ThemeManager.applyTheme(alert);
        alert.showAndWait();
    }
}
