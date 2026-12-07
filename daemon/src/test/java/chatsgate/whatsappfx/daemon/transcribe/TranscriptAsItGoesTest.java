package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.StubCallEngine;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRP 0013: the transcript is on disk while the call is still going (a stop in the middle loses nothing said before it), under one
 * name for the whole call, written whole each time (no temporary file left), and once more when the call ends.
 */
class TranscriptAsItGoesTest {

    /** Speech at 1-3 s and 4.5-6 s, then silence to 40 s: the call goes on long after the first lines are final. */
    static Path speechThenSilence(Path dir) throws IOException {
        var n = 16000 * 40;
        var b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(n * 2);
        for (var i = 0; i < n; i++) {
            var t = i / 16000.0;
            b.putShort((short) ((t >= 1 && t < 3) || (t >= 4.5 && t < 6) ? 8000 * Math.sin(i * 0.2) : 0));
        }
        return Files.write(dir.resolve("speech.wav"), b.array());
    }

    static List<Path> files(Path folder, String ext) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (var s = Files.list(folder)) { return s.filter(p -> p.getFileName().toString().endsWith(ext)).toList(); }
    }

    @Test
    void onDiskWhileTheCallGoesOnThenSavedUnderTheSameName() throws Exception {
        var dir = Files.createTempDirectory("asitgoes");
        var folder = dir.resolve("transcripts");
        var session = StubCallEngine.withWavs(null, speechThenSilence(dir), 10).answer("c1@s.whatsapp.net", "G1", false);
        Decoder fake = f -> "heard " + Math.round(f.length / 16000.0 * 10) / 10.0 + "s";
        var tr = new CallTranscription(new Config(), session, "Asha", line -> { }, folder, () -> Engines.just(new SegmentingStt(CompletableFuture.completedFuture(fake))));
        for (var i = 0; i < 200 && files(folder, ".md").isEmpty(); i++) Thread.sleep(50);
        var during = files(folder, ".md");
        assertEquals(1, during.size(), "a transcript file appears while the call goes on");
        assertTrue(session.phase().live(), "the call is still live when it is there");
        var first = Files.readString(during.getFirst());
        assertTrue(first.contains("**Asha**") && first.contains("heard "), first);
        assertEquals(1, files(folder, ".json").size(), "its machine record beside it");

        session.hangup();
        for (var i = 0; i < 200 && tr.saved() == null; i++) Thread.sleep(50);
        assertEquals(CallPhase.ENDED, session.phase());
        assertNotNull(tr.saved(), "saved once more at the end");
        assertEquals(during.getFirst(), tr.saved(), "the same name for the whole call");
        assertEquals(1, files(folder, ".md").size(), "no second file");
        assertTrue(files(folder, ".tmp").isEmpty(), "no temporary file left");
        var last = Files.readString(tr.saved());
        assertTrue(last.length() >= first.length(), "the end holds at least what was written during the call");
    }
}
