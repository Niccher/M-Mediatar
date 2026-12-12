package com.nicch.mediatar;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class TimelineAndStorageTest {

    @Test
    void droppedFileUriPercentDecoding() {
        File decoded = TimelinePane.resolveDroppedFile("file:///tmp/my%20video%20clip.mp4");
        assertNotNull(decoded);
        assertEquals("/tmp/my video clip.mp4", decoded.getAbsolutePath());
    }

    @Test
    void timelineClipCopyAndMergeRules() {
        MainWorkhorse.TimelineClip tA = new MainWorkhorse.TimelineClip("Same", 0, 2, 0);
        tA.setTextColor("#112233");
        tA.setFontSize(42);
        tA.setDurationCustomized(true);

        MainWorkhorse.TimelineClip copy = tA.copy();
        assertNotSame(tA, copy);
        assertEquals("Same", copy.getTextContent());
        assertEquals("#112233", copy.getTextColor());
        assertEquals(42, copy.getFontSize());
        assertTrue(copy.isDurationCustomized());

        MainWorkhorse.TimelineClip tB = new MainWorkhorse.TimelineClip("Same", 2, 3, 0);
        MainWorkhorse.TimelineClip tC = new MainWorkhorse.TimelineClip("Other", 2, 3, 0);
        assertTrue(TimelinePane.canMergeClips(tA, tB, MainWorkhorse.TrackType.TEXT));
        assertFalse(TimelinePane.canMergeClips(tA, tC, MainWorkhorse.TrackType.TEXT));
    }

    @Test
    void colorParsingAndFormatting() {
        assertEquals(Color.WHITE, MainWorkhorse.parseColorSafe(null));
        assertEquals(Color.WHITE, MainWorkhorse.parseColorSafe("invalid"));
        assertEquals("#ff0080", MainWorkhorse.formatHexColor(Color.web("#ff0080")));
    }

    @Test
    void workspaceStorageRejectsRegularFileAndPersistsKey(@TempDir Path tmp) throws Exception {
        File regularFile = tmp.resolve("not_a_dir.txt").toFile();
        Files.writeString(regularFile.toPath(), "data");
        WorkspaceStorage.setExportDirectory(regularFile);
        assertNotEquals(regularFile, WorkspaceStorage.getExportDirectory());

        Path keyPath = tmp.resolve("project.key");
        byte[] sampleKey = new byte[32];
        for (int i = 0; i < 32; i++) sampleKey[i] = (byte) (i + 1);
        assertTrue(WorkspaceStorage.writeKeyFile(keyPath, Base64.getEncoder().encodeToString(sampleKey)));
        assertArrayEquals(sampleKey, WorkspaceStorage.readKeyFile(keyPath));
    }

    @Test
    void platformUtilsCommandDetection() {
        assertTrue(PlatformUtils.isCommandAvailable("sh"));
        assertFalse(PlatformUtils.isCommandAvailable("definitely_nonexistent_mediatar_cmd_xyz"));
        assertNotNull(PlatformUtils.detectFileManager());
    }

    @Test
    void platformUtilsUrlValidationAndFfmpegProbe() {
        assertTrue(PlatformUtils.isValidHttpUrl("https://github.com/Niccher/M-Mediatar"));
        assertTrue(PlatformUtils.isValidHttpUrl("  http://example.org/docs  "));

        assertFalse(PlatformUtils.isValidHttpUrl(null));
        assertFalse(PlatformUtils.isValidHttpUrl(""));
        assertFalse(PlatformUtils.isValidHttpUrl("https://"));
        assertFalse(PlatformUtils.isValidHttpUrl("javascript:alert(1)"));
        assertFalse(PlatformUtils.isValidHttpUrl("file:///etc/passwd"));
        assertFalse(PlatformUtils.isValidHttpUrl("https://example.org/path with space"));
        assertFalse(PlatformUtils.isValidHttpUrl("https://example.org/\nmalicious"));

        // Verify detectFfmpegVersion() never throws and returns consistent cached output
        String v1 = PlatformUtils.detectFfmpegVersion();
        String v2 = PlatformUtils.detectFfmpegVersion();
        assertEquals(v1, v2);
    }
}
