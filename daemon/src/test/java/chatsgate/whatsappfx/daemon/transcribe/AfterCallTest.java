package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The transcript after the call (PRP 0023): a stereo recording played through the transcriber with a stand-in decoder. */
class AfterCallTest {

    /** 10 s: the left voice speaks from 1 s to 3 s, the right voice from 5 s to 7 s. */
    static Path stereo(Path dir) throws Exception {
        var n = 16000 * 10;
        var b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 4).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(16000).putInt(64000)
                .putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(n * 4);
        for (var i = 0; i < n; i++) {
            var t = i / 16000.0;
            b.putShort((short) (t >= 1 && t < 3 ? 8000 * Math.sin(i * 0.2) : 0));
            b.putShort((short) (t >= 5 && t < 7 ? 8000 * Math.sin(i * 0.3) : 0));
        }
        var f = dir.resolve("call.wav");
        Files.write(f, b.array());
        return f;
    }

    @Test
    void bothVoicesOfARecordingBecomeASavedTranscript() throws Exception {
        var dir = Files.createTempDirectory("aftercall");
        Decoder fake = f -> "words " + Math.round(f.length / 16000.0) + "s";
        var engines = Engines.just(new SegmentingStt(CompletableFuture.completedFuture(fake), () -> { }, "stand-in", false));
        var md = AfterCall.run(engines, stereo(dir), "Asha", "C1", dir.resolve("transcripts"));
        assertNotNull(md);
        var text = Files.readString(md);
        assertTrue(text.contains("**Me** 00:0"), text);
        assertTrue(text.contains("**Asha** 00:0"), text);
        assertTrue(text.indexOf("**Me**") < text.indexOf("**Asha**"), "in the order spoken: " + text);
        assertTrue(text.contains("after the call"), text);
        assertTrue(Files.exists(dir.resolve("transcripts").resolve(md.getFileName().toString().replace(".md", ".json"))));
    }

    @Test
    void noEngineMeansNoTranscriptAndNoCrash() throws Exception {
        var dir = Files.createTempDirectory("aftercall");
        assertNull(AfterCall.run(new Engines(null, List.of(), null, "nothing"), stereo(dir), "Asha", "C1", dir.resolve("t")));
    }

    @Test
    void aFileThatIsNotStereoIsRefusedNotPlayed() throws Exception {
        var dir = Files.createTempDirectory("aftercall");
        var bad = dir.resolve("bad.wav");
        Files.write(bad, new byte[100]);
        Decoder fake = f -> "x";
        assertNull(AfterCall.run(Engines.just(new SegmentingStt(CompletableFuture.completedFuture(fake))), bad, "Asha", "C1", dir.resolve("t")));
    }

    @Test
    void theSettingChoosesWhen() {
        var c = new Config();
        assertEquals("live", c.transcriptionWhen());
        assertFalse(c.transcribeAfter());
        c.transcriptionWhen("after");
        assertEquals("after", c.transcriptionWhen());
        assertTrue(c.transcribeAfter());
        c.callTranscription(false);
        assertFalse(c.transcribeAfter(), "off is off");
    }
}
