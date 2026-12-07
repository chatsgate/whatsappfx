package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.StubCallEngine;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A WAV file played through the stub call engine into the audio tap and the transcriber. The first test uses a stand-in decoder and
 * always runs; the second needs a real engine: WHATSAPPFX_TEST_WAV (16-bit wav), WHATSAPPFX_STT_SERVER and WHATSAPPFX_STT_MODEL.
 */
class CallTranscriptionTest {

    static Path wavOrNull() {
        var v = System.getenv("WHATSAPPFX_TEST_WAV");
        return v == null || v.isBlank() ? null : Path.of(v);
    }

    static Path tone(Path dir) throws Exception {
        // 1 s silence, 2 s loud tone, 1.5 s silence, 1.5 s loud tone, silence: two utterances
        var n = 16000 * 8;
        var b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(n * 2);
        for (var i = 0; i < n; i++) {
            var t = i / 16000.0;
            var loud = (t >= 1 && t < 3) || (t >= 4.5 && t < 6);
            b.putShort((short) (loud ? 8000 * Math.sin(i * 0.2) : 0));
        }
        var f = dir.resolve("tone.wav");
        Files.write(f, b.array());
        return f;
    }

    @Test
    void remoteSpeechBecomesLabelledLinesAndASavedFile() throws Exception {
        var dir = Files.createTempDirectory("trtest");
        var engine = StubCallEngine.withWavs(null, tone(dir), 2);
        var lines = new CopyOnWriteArrayList<TranscriptLine>();
        var session = engine.answer("c1@s.whatsapp.net", "T1", false);
        Decoder fake = f -> "heard " + Math.round(f.length / 16000.0 * 10) / 10.0 + "s";
        var tr = new CallTranscription(new Config(), session, "Asha", lines::add, dir.resolve("transcripts"), () -> Engines.just(new SegmentingStt(CompletableFuture.completedFuture(fake))));
        for (var i = 0; i < 400 && session.phase() != CallPhase.ENDED; i++) Thread.sleep(50);
        assertEquals(CallPhase.ENDED, session.phase());
        for (var i = 0; i < 100 && tr.saved() == null; i++) Thread.sleep(50);
        assertNotNull(tr.saved(), "the transcript file is saved when the call ends");
        var text = Files.readString(tr.saved());
        assertTrue(text.contains("**Asha**"), text);
        assertFalse(text.contains("**Me**"), "the local side said nothing");
        assertEquals(2, text.split(java.util.regex.Pattern.quote("**Asha**"), -1).length - 1, text);
        assertTrue(lines.stream().anyMatch(TranscriptLine::partial), "a long utterance gives a partial first");
        assertTrue(tr.saved().getFileName().toString().endsWith("-Asha.md"));
    }

    @Test
    void realEngineOnAWavFile() throws Exception {
        var wav = wavOrNull();
        var exe = System.getenv("WHATSAPPFX_STT_SERVER");
        var model = System.getenv("WHATSAPPFX_STT_MODEL");
        Assumptions.assumeTrue(wav != null && exe != null && model != null, "no engine configured");
        var dir = Files.createTempDirectory("trreal");
        var engine = StubCallEngine.withWavs(wav, wav, 2);
        var lines = new CopyOnWriteArrayList<TranscriptLine>();
        var session = engine.answer("c1@s.whatsapp.net", "T2", false);
        var config = new Config();
        var tr = new CallTranscription(config, session, "Asha", lines::add, dir.resolve("transcripts"), () -> Engines.just(LocalEngine.start(config)));
        assertNull(tr.problem());
        for (var i = 0; i < 1200 && session.phase() != CallPhase.ENDED; i++) Thread.sleep(50);
        for (var i = 0; i < 1200 && tr.saved() == null; i++) Thread.sleep(100);
        assertNotNull(tr.saved(), "problem: " + tr.problem());
        var text = Files.readString(tr.saved());
        System.out.println(text);
        assertTrue(text.contains("**Asha**") && text.contains("**Me**"), text);
    }
}
