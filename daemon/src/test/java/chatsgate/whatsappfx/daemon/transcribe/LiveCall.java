package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.StubCallEngine;
import chatsgate.whatsappfx.daemon.record.CallFiling;
import chatsgate.whatsappfx.daemon.record.CallRecorder;
import chatsgate.whatsappfx.daemon.record.Recording;
import chatsgate.whatsappfx.daemon.record.Recordings;
import com.google.gson.JsonObject;

import module java.base;

/**
 * One stub call at real pace with the real engines of the settings (Deepgram, Groq, keys from the shared key files) and the
 * recorder filing into a scratch media root: every line event with the moment it arrived, the saved transcript, the recording.
 */
final class LiveCall {

    final List<Long> at = new CopyOnWriteArrayList<>();
    final List<TranscriptLine> events = new CopyOnWriteArrayList<>();
    final List<JsonObject> journal = new CopyOnWriteArrayList<>();
    Recording rec;
    CallTranscription tr;
    long t0;
    String state;

    LiveCall run(Path dir, String callId, short[] local, short[] remote) throws Exception {
        var session = StubCallEngine.withWavs(SpeechWavs.write(dir.resolve(callId + "-local.wav"), local), SpeechWavs.write(dir.resolve(callId + "-remote.wav"), remote), 60)
                .answer("15550002222@s.whatsapp.net", callId, false);
        rec = Recordings.begin("default", "15550002222@s.whatsapp.net", "Asha", "Asha", callId, dir.resolve("media-scratch"), "+15550001111");
        var folder = Recordings.folder();
        var wav = folder.resolve(rec.stem() + ".wav");
        CallRecorder.attach(session, wav, s -> CallFiling.file(rec, folder, wav, s, true, journal::add));
        var config = new Config();
        tr = new CallTranscription(config, session, "Asha", l -> { at.add(System.nanoTime()); events.add(l); }, dir.resolve("transcripts"), () -> Engines.of(config));

        for (var i = 0; i < 1200 && session.phase() != CallPhase.ENDED; i++) {
            Thread.sleep(50);
            if (state == null || i % 20 == 0) state = tr.state() == null ? state : tr.state();
        }
        for (var i = 0; i < 1200 && (tr.saved() == null || journal.isEmpty() || rec.driveTranscript() == null); i++) Thread.sleep(50);
        t0 = tr.clock.zero;
        return this;
    }

    /** The last state of each line, ordered by start. */
    List<TranscriptLine> lines() {
        var last = new LinkedHashMap<String, TranscriptLine>();
        for (var e : events) last.put(e.id(), e);
        return last.values().stream().filter(l -> !l.partial()).sorted(Comparator.comparingDouble(TranscriptLine::start)).toList();
    }

    double arrived(String id, LineState state) {
        for (var i = 0; i < events.size(); i++)
            if (events.get(i).id().equals(id) && events.get(i).state() == state) return (at.get(i) - t0) / 1e9;
        return Double.NaN;
    }

    /** Each line with its times: when it started and ended in the audio, and how long after its end the final and the enhanced text came. */
    String report() {
        var sb = new StringBuilder("engines: " + state + "\n");
        for (var l : lines()) {
            var fin = arrived(l.id(), LineState.FINAL);
            var enh = arrived(l.id(), LineState.ENHANCED);
            var partial = arrived(l.id(), LineState.PARTIAL);
            sb.append(String.format(Locale.ROOT, "%s %-4s %5.2f-%5.2f s  first partial +%.2f s after start, final +%.2f s after end, enhanced +%.2f s after final%s%n   text: %s%n   live: %s%n",
                    l.id(), l.speaker(), l.start(), l.end(), partial - l.start(), fin - l.end(), enh - fin, l.overlap() ? "  OVERLAP" : "", l.text(), l.original()));
        }
        return sb.toString();
    }
}
