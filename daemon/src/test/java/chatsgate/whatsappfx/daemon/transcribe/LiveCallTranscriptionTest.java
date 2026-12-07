package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.daemon.record.AudioDeletion;
import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.record.Recordings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Against the real services, so only with WHATSAPPFX_LIVE_STT=1 and WHATSAPPFX_LIVE_WAVS (a folder of Windows speech voices'
 * sentences: r1 r2 ro by one voice for the other side, l1 lo by another for this PC). Level 1: turns taken in order; level 2: both
 * speak at once. Both calls are also recorded into a scratch media root and checked channel by channel.
 */
@EnabledIfEnvironmentVariable(named = "WHATSAPPFX_LIVE_STT", matches = "1")
class LiveCallTranscriptionTest {

    static Path wav(String n) { return Path.of(System.getenv("WHATSAPPFX_LIVE_WAVS")).resolve(n + ".wav"); }

    static String all(List<TranscriptLine> lines, PcmDirection d) {
        return lines.stream().filter(l -> l.channel() == d).map(TranscriptLine::text).reduce("", (a, b) -> a + " " + b).toLowerCase(Locale.ROOT);
    }

    @Test
    void level1BothVoicesLabelledEnhancedAndRecorded() throws Exception {
        var dir = Files.createTempDirectory("live1");
        var call = new LiveCall().run(dir, "LIVE1" + Long.toHexString(System.nanoTime()).toUpperCase(Locale.ROOT),
                SpeechWavs.timeline(17, wav("l1"), 6.0), SpeechWavs.timeline(17, wav("r1"), 0.5, wav("r2"), 11.0));
        System.out.println("LEVEL 1\n" + call.report() + "\nsaved:\n" + Files.readString(call.tr.saved()));
        var lines = call.lines();
        var them = all(lines, PcmDirection.REMOTE);
        var me = all(lines, PcmDirection.LOCAL);
        assertTrue(them.contains("library") && them.contains("thursday"), them);
        assertTrue(me.contains("lunch"), me);
        assertFalse(me.contains("library") || them.contains("lunch"), "each voice only on its own channel");
        assertTrue(lines.stream().allMatch(l -> l.speaker().equals(l.channel() == PcmDirection.LOCAL ? "Me" : "Asha")));
        assertTrue(lines.stream().noneMatch(TranscriptLine::overlap), "turns taken in order do not overlap");
        var enhanced = lines.stream().filter(l -> l.state() == LineState.ENHANCED).toList();
        assertFalse(enhanced.isEmpty(), "Groq replaced the live text");
        assertTrue(enhanced.stream().allMatch(l -> l.original() != null && l.enhancer().equals("groq whisper-large-v3") && l.engine().startsWith("deepgram")));
        var saved = Files.readString(call.tr.saved());
        assertTrue(saved.contains("**Asha**") && saved.contains("**Me**") && saved.contains("· enhanced") && saved.contains("> live (deepgram"), saved);
        recording(call, "lunch", "library");
    }

    @Test
    void level2BothSpeakAtOnce() throws Exception {
        var dir = Files.createTempDirectory("live2");
        var local = SpeechWavs.timeline(9, wav("lo"), 1.0);
        var remote = SpeechWavs.timeline(9, wav("ro"), 2.0);
        var l = SpeechWavs.span(local);
        var r = SpeechWavs.span(remote);
        System.out.printf(Locale.ROOT, "LEVEL 2 ground truth: Me %.2f-%.2f s, Asha %.2f-%.2f s, both at once %.2f s%n", l[0], l[1], r[0], r[1], Math.min(l[1], r[1]) - Math.max(l[0], r[0]));
        var call = new LiveCall().run(dir, "LIVE2" + Long.toHexString(System.nanoTime()).toUpperCase(Locale.ROOT), local, remote);
        System.out.println(call.report() + "\nsaved:\n" + Files.readString(call.tr.saved()));
        var lines = call.lines();
        var mine = lines.stream().filter(x -> x.channel() == PcmDirection.LOCAL && x.text().toLowerCase(Locale.ROOT).contains("bicycle")).findFirst().orElseThrow();
        var theirs = lines.stream().filter(x -> x.channel() == PcmDirection.REMOTE && x.text().toLowerCase(Locale.ROOT).contains("lantern")).findFirst().orElseThrow();
        assertEquals("Me", mine.speaker());
        assertEquals("Asha", theirs.speaker());
        assertTrue(mine.overlap() && theirs.overlap(), "both flagged");
        assertTrue(mine.start() < theirs.start(), "Me began first");
        assertTrue(lines.indexOf(mine) < lines.indexOf(theirs), "ordered by start");
        assertFalse(mine.text().toLowerCase(Locale.ROOT).contains("lantern") || theirs.text().toLowerCase(Locale.ROOT).contains("bicycle"), "no cross-talk between channels");
        var saved = Files.readString(call.tr.saved());
        assertTrue(saved.indexOf("**Me**") < saved.indexOf("**Asha**") && saved.contains("· overlap"), saved);
        recording(call, "bicycle", "lantern");
    }

    /** The call's recording: filed by the attachments' rule in the scratch root, left the microphone and right the other side (heard by Whisper), the transcript beside it, and deleting it keeps the transcripts. */
    static void recording(LiveCall call, String mine, String theirs) throws Exception {
        var rec = call.rec;
        assertNotNull(rec.drive(), "filed on the drive");
        var drive = Path.of(rec.drive());
        assertTrue(drive.toString().contains("media-scratch") && drive.getFileName().toString().endsWith("_call-Asha.opus"), drive.toString());
        assertTrue(Files.isRegularFile(Path.of(rec.local())), "a local copy is kept");
        var md = drive.resolveSibling(rec.stem() + ".md");
        assertTrue(Files.isRegularFile(md), "the transcript beside the audio");
        var stereo = SpeechWavs.decodeStereo(drive);
        var local = Path.of(rec.local());
        var left = new short[stereo.length / 2];
        var right = new short[stereo.length / 2];
        for (var i = 0; i < left.length; i++) { left[i] = stereo[2 * i]; right[i] = stereo[2 * i + 1]; }

        var whisper = Engines.of(new Config()).enhancer();
        var heardLeft = String.valueOf(whisper.enhance(left, "x ".repeat(40))).toLowerCase(Locale.ROOT);
        var heardRight = String.valueOf(whisper.enhance(right, "x ".repeat(40))).toLowerCase(Locale.ROOT);
        System.out.println("recording " + drive.getFileName() + " (" + rec.seconds() + " s): left heard \"" + heardLeft + "\", right heard \"" + heardRight + "\"");
        assertTrue(heardLeft.contains(mine) && !heardLeft.contains(theirs), "left is this PC: " + heardLeft);
        assertTrue(heardRight.contains(theirs) && !heardRight.contains(mine), "right is the other side: " + heardRight);
        AudioDeletion.delete(Recordings.folder(), rec);
        assertFalse(Files.exists(drive) || Files.exists(local), "the audio is gone, here and on the drive");
        assertTrue(Files.isRegularFile(md) && Files.isRegularFile(call.tr.saved()), "transcripts stay");
    }
}
