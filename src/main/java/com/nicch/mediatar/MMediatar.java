package com.nicch.mediatar;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import javafx.scene.image.Image;

/**
 * Handles workspace initialization and boots the main FXML application window.
 */
public class MMediatar extends Application {

    private static Scene scene;

    @Override
    public void start(Stage stage) {
        WorkspaceStorage.initDefaults();
        stage.setTitle("MMediatar");
        
        applyAppIcons(stage);

        try {
            String resourcePath = "/com/nicch/mediatar/mainworkhorse.fxml";
            FXMLLoader fxmlLoader = new FXMLLoader(MMediatar.class.getResource(resourcePath));
            Parent root = fxmlLoader.load();
            if (root == null) {
                throw new IOException("Critical Error: Resource stream resolved null root tree: " + resourcePath);
            }
            MainWorkhorse controller = fxmlLoader.getController();
            javafx.geometry.Rectangle2D bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
            double initialWidth = Math.min(1440, Math.max(960, bounds.getWidth() - 40));
            double initialHeight = Math.min(900, Math.max(600, bounds.getHeight() - 60));
            
            scene = new Scene(root, initialWidth, initialHeight);
            stage.setScene(scene);
            stage.setMinWidth(960);
            stage.setMinHeight(600);
            stage.setMaximized(true);
            stage.setOnCloseRequest(event -> {
                if (controller != null && !controller.confirmExitIfUnsaved()) {
                    event.consume();
                } else if (controller != null) {
                    AppLog.info("APP", "Shutting down MMediatar...");
                    controller.shutdownResources();
                }
            });
            stage.show();
            AppLog.info("APP", "Workspace ready (log file: " + AppLog.getLogFilePath() + ")");
        } catch (IOException e) {
            AppLog.error("APP", "Workspace layout launch failed", e);
            Platform.exit();
        }
    }

    /**
     * Applies standard multi-resolution icons (16, 32, 48, 64, 128, 256, 512) to the given Stage.
     *
     * @param targetStage the JavaFX stage to attach icons to
     */
    public static void applyAppIcons(Stage targetStage) {
        if (targetStage == null) return;
        int[] sizes = {16, 32, 48, 64, 128, 256, 512};
        for (int size : sizes) {
            String path = "/com/nicch/mediatar/icon_" + size + ".png";
            try (java.io.InputStream is = MMediatar.class.getResourceAsStream(path)) {
                if (is != null) {
                    targetStage.getIcons().add(new Image(is));
                }
            } catch (Exception ignored) {
            }
        }
        if (targetStage.getIcons().isEmpty()) {
            try (java.io.InputStream is = MMediatar.class.getResourceAsStream("/com/nicch/mediatar/icon.png")) {
                if (is != null) {
                    targetStage.getIcons().add(new Image(is));
                }
            } catch (Exception ignored) {
            }
        }
    }
}