package com.nicch.mediatar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ExportPipelineTest {

    @Test
    void exportConfigValidationEnforcesAllowlists(@TempDir Path tmp) {
        File out = tmp.resolve("render.mp4").toFile();
        assertDoesNotThrow(() ->
            new ExportConfig("1920x1080", 30, "5000k", "192k", "libx264", "aac", ".mp4", out, null).validate()
        );
        assertDoesNotThrow(() ->
            new ExportConfig("1280x720", 30, "2000k", "128k", "vp9", "libopus", ".webm", tmp.resolve("r.webm").toFile(), null).validate()
        );

        assertThrows(IllegalArgumentException.class, () ->
            new ExportConfig("1920x1080;evil", 30, "5000k", "192k", "libx264", "aac", ".mp4", out, null).validate()
        );
        assertThrows(IllegalArgumentException.class, () ->
            new ExportConfig("1920x1080", 30, "5000k;rm", "192k", "libx264", "aac", ".mp4", out, null).validate()
        );
        assertThrows(IllegalArgumentException.class, () ->
            new ExportConfig("1920x1080", 30, "5000k", "192k", "copy", "aac", ".mp4", out, null).validate()
        );
        assertThrows(IllegalArgumentException.class, () ->
            new ExportConfig("1920x1080", 30, "5000k", "192k", "libx264", "opus", ".webm", out, null).validate()
        );
    }

    @Test
    void exporterSanitizationAndFilterHelpers() {
        assertEquals("0xff00aa", Exporter.sanitizeHexColor("#ff00aa"));
        assertEquals("0xffffff", Exporter.sanitizeHexColor("white:enable=1,movie=/etc/passwd"));
        assertEquals("0xffffff", Exporter.sanitizeHexColor(null));

        assertEquals("a\\:b\\'c\\[d\\]", Exporter.escapeFilterPath("a:b'c[d]"));
        assertEquals("it'\\''s.mp4", Exporter.escapeConcatPath("it's.mp4"));

        assertEquals("atempo=0.5,atempo=0.5000", Exporter.buildAtempoChain(0.25));
        assertEquals("atempo=1.0000", Exporter.buildAtempoChain(1.0));
        assertEquals("atempo=2.0,atempo=2.0000", Exporter.buildAtempoChain(4.0));

        List<String> x264 = new ArrayList<>();
        Exporter.addVideoPresetIfSupported(x264, "libx264");
        assertEquals(2, x264.size());

        List<String> vp9 = new ArrayList<>();
        Exporter.addVideoPresetIfSupported(vp9, "vp9");
        assertTrue(vp9.isEmpty());

        assertEquals("(W/2)+(0.5000*W/2)-(w/2)", Exporter.buildOverlayAxisExpr('W', 'w', 320.0, 640.0));
    }

    @Test
    void destinationFilenameBlocksTraversal(@TempDir Path tmp) {
        File safe = ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "My_Render", ".mp4");
        assertEquals("My_Render.mp4", safe.getName());

        File doubleDot = ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "clip..v2", ".mp4");
        assertEquals("clip..v2.mp4", doubleDot.getName());

        assertThrows(IllegalArgumentException.class, () ->
            ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "../../.bashrc", ".mp4")
        );
        assertThrows(IllegalArgumentException.class, () ->
            ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "..", ".mp4")
        );
        assertThrows(IllegalArgumentException.class, () ->
            ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "sub/dir", ".mp4")
        );
        assertThrows(IllegalArgumentException.class, () ->
            ExportDialogController.resolveSafeDestinationFile(tmp.toFile(), "bad\nname", ".mp4")
        );
    }

    @Test
    void failedExportCleansUpTempDirectory(@TempDir Path tmp) throws Exception {
        Path sysTmp = Path.of(System.getProperty("java.io.tmpdir"));
        Set<String> before = Files.list(sysTmp)
                .map(p -> p.getFileName().toString())
                .filter(n -> n.startsWith("mediatar_export"))
                .collect(Collectors.toSet());

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(true);
        ExportConfig cfg = new ExportConfig(
            "1920x1080", 30, "5000k", "192k", "libx264", "aac", ".mp4",
            tmp.resolve("empty.mp4").toFile(),
            new ExportConfig.LogCallback() {
                @Override public void onLog(String message) {}
                @Override public void onComplete(boolean success, File outputFile) {
                    succeeded.set(success);
                    latch.countDown();
                }
            }
        );

        assertNotNull(Exporter.exportTimeline(Collections.emptyList(), cfg));
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        assertFalse(succeeded.get());

        Set<String> after = Files.list(sysTmp)
                .map(p -> p.getFileName().toString())
                .filter(n -> n.startsWith("mediatar_export"))
                .collect(Collectors.toSet());
        after.removeAll(before);
        assertTrue(after.isEmpty(), "Leaked temp dirs: " + after);
    }
}
