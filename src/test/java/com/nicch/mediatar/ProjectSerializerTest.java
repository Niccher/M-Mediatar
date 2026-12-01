package com.nicch.mediatar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.SAXParseException;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProjectSerializerTest {

    @Test
    void saveAndLoadV2RoundTripWithRandomIvAndSpecialChars(@TempDir Path tmp) throws Exception {
        List<MainWorkhorse.TimelineTrack> tracks = new ArrayList<>();
        MainWorkhorse.TimelineTrack t1 = new MainWorkhorse.TimelineTrack("T1", MainWorkhorse.TrackType.TEXT);
        MainWorkhorse.TimelineClip clip = new MainWorkhorse.TimelineClip("O'Reilly: 100% [HD] & <Safe>", 1.5, 4.0, 0);
        clip.setTextColor("#00ff88");
        clip.setFontSize(36);
        t1.getClips().add(clip);
        tracks.add(t1);

        File f1 = tmp.resolve("proj1.mediatar").toFile();
        File f2 = tmp.resolve("proj2.mediatar").toFile();
        File fShort = tmp.resolve("a").toFile();

        ProjectSerializer.saveProject(f1, Collections.emptyList(), tracks);
        ProjectSerializer.saveProject(f2, Collections.emptyList(), tracks);
        ProjectSerializer.saveProject(fShort, Collections.emptyList(), tracks);

        byte[] b1 = Files.readAllBytes(f1.toPath());
        byte[] b2 = Files.readAllBytes(f2.toPath());
        assertTrue(b1.length > 33);
        assertEquals('M', b1[0]);
        assertEquals('D', b1[1]);
        assertEquals('T', b1[2]);
        assertEquals('R', b1[3]);
        assertEquals(0x02, b1[4]);
        assertFalse(Arrays.equals(b1, b2), "Distinct random IVs must produce distinct ciphertexts");

        ProjectSerializer.LoadedProject loaded = ProjectSerializer.loadProject(f1);
        assertEquals(1, loaded.tracks.size());
        assertEquals(1, loaded.tracks.get(0).clips.size());
        assertEquals("O'Reilly: 100% [HD] & <Safe>", loaded.tracks.get(0).clips.get(0).textContent);
        assertEquals("#00ff88", loaded.tracks.get(0).clips.get(0).textColor);
        assertEquals(36, loaded.tracks.get(0).clips.get(0).fontSize);
        assertEquals(1, ProjectSerializer.loadProject(fShort).tracks.size());
    }

    @Test
    void tamperedCiphertextAndIvAreRejected(@TempDir Path tmp) throws Exception {
        List<MainWorkhorse.TimelineTrack> tracks = Collections.singletonList(
            new MainWorkhorse.TimelineTrack("T1", MainWorkhorse.TrackType.TEXT)
        );
        File file = tmp.resolve("valid.mediatar").toFile();
        ProjectSerializer.saveProject(file, Collections.emptyList(), tracks);
        byte[] raw = Files.readAllBytes(file.toPath());

        byte[] tamperedCt = Arrays.copyOf(raw, raw.length);
        tamperedCt[tamperedCt.length - 1] ^= 0x01;
        File fCt = tmp.resolve("tampered_ct.mediatar").toFile();
        Files.write(fCt.toPath(), tamperedCt);
        assertThrows(AEADBadTagException.class, () -> ProjectSerializer.loadProject(fCt));

        byte[] tamperedIv = Arrays.copyOf(raw, raw.length);
        tamperedIv[6] ^= 0xFF;
        File fIv = tmp.resolve("tampered_iv.mediatar").toFile();
        Files.write(fIv.toPath(), tamperedIv);
        assertThrows(AEADBadTagException.class, () -> ProjectSerializer.loadProject(fIv));
    }

    @Test
    void xxeDoctypePayloadIsBlocked(@TempDir Path tmp) throws Exception {
        String xxeXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/hostname\">]>"
                + "<project version=\"1.0\"><mediaPool><file>&xxe;</file></mediaPool><tracks/></project>";
        Cipher legacy = Cipher.getInstance("AES/ECB/PKCS5Padding");
        legacy.init(Cipher.ENCRYPT_MODE, new SecretKeySpec("MediatarKeySec26".getBytes(StandardCharsets.UTF_8), "AES"));
        File fXxe = tmp.resolve("xxe.mediatar").toFile();
        Files.write(fXxe.toPath(), legacy.doFinal(xxeXml.getBytes(StandardCharsets.UTF_8)));

        assertThrows(SAXParseException.class, () -> ProjectSerializer.loadProject(fXxe));
    }

    @Test
    void legacyV1ProjectStillLoads(@TempDir Path tmp) throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project version=\"1.0\"><mediaPool/><tracks><track name=\"T1\" type=\"TEXT\"/></tracks></project>";
        Cipher legacy = Cipher.getInstance("AES/ECB/PKCS5Padding");
        legacy.init(Cipher.ENCRYPT_MODE, new SecretKeySpec("MediatarKeySec26".getBytes(StandardCharsets.UTF_8), "AES"));
        File fLegacy = tmp.resolve("legacy.mediatar").toFile();
        Files.write(fLegacy.toPath(), legacy.doFinal(xml.getBytes(StandardCharsets.UTF_8)));

        ProjectSerializer.LoadedProject loaded = ProjectSerializer.loadProject(fLegacy);
        assertEquals(1, loaded.tracks.size());
        assertEquals("T1", loaded.tracks.get(0).name);
    }
}
