package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.daemon.call.CallPhase;

import module java.base;

/**
 * What the window remembers of the call as it goes, for the notes in the stream and the strip on the ended screen: the stretches
 * transcribed (on, off, on again), when the microphone was muted, when the engine changed, and a microphone or speaker that did not open.
 */
final class CallTrack {

    final CallWindow w;
    final List<double[]> spans = new ArrayList<>();
    boolean wasOn, wasMuted;
    String noticed;
    LiveEngine wasEngine = LiveEngine.CLOUD;

    CallTrack(CallWindow w) { this.w = w; }

    double sec(long ms) { return (ms - w.zero()) / 1000.0; }

    String hms(long ms) { return StreamContext.TIME.format(Instant.ofEpochMilli(ms).atZone(w.ctx.zone)); }

    void follow(CallPhase phase, boolean on) {
        var now = System.currentTimeMillis();
        var active = phase == CallPhase.ACTIVE;
        if (active && on && !wasOn) spans.add(new double[]{sec(now), Double.MAX_VALUE});
        if ((!on || !active) && wasOn && !spans.isEmpty() && spans.getLast()[1] == Double.MAX_VALUE) spans.getLast()[1] = sec(now);
        wasOn = on && active;
        var muted = w.session.muted();
        if (active && muted != wasMuted && w.transcriptLayout)
            w.model.note(sec(now), muted ? "You muted at " + hms(now) + " · your side is not transcribed while muted" : "You unmuted at " + hms(now), false);
        wasMuted = muted;
        sound(now);
        if (!on || !active || w.feed == null) return;
        var engine = w.feed.engine();
        if (engine != wasEngine) {
            var old = wasEngine;
            var at = Math.min(sec(now), w.model.lines.values().stream().filter(l -> !l.partial() && engineOf(l) == old).mapToDouble(CallLine::end).max().orElse(sec(now)) + 0.01);
            w.model.note(at, hmsAt(at) + " · " + switch (engine) {
                case LOCAL -> "switched to this " + chatsgate.whatsappfx.wire.Os.DEVICE + " · the first words may take a few seconds";
                case GROQ_ALONE -> "Deepgram stopped answering · Groq writes whole sentences now";
                case STOPPED -> "transcription stopped · no speech service answers";
                case CLOUD -> "Deepgram is back";
            }, engine != LiveEngine.CLOUD);
            wasEngine = engine;
            w.draw();
        }
    }

    /** No microphone, no speaker, or another device than the default: said in the stream once, whether transcribed or not. */
    void sound(long now) {
        var notice = w.session.soundNotice();
        if (notice == null || notice.equals(noticed)) return;
        noticed = notice;
        for (var line : notice.split("\n")) w.model.note(Math.max(0, sec(now)), line, true);
        w.draw();
    }

    /** Which engine wrote a line: a switch note goes right after the last line of the engine before it. */
    static LiveEngine engineOf(CallLine l) { return l.local() ? LiveEngine.LOCAL : l.groq() ? LiveEngine.GROQ_ALONE : LiveEngine.CLOUD; }

    /** F6 was pressed and the transcription is now {@code on}. */
    void switched(boolean on) {
        var now = System.currentTimeMillis();
        if (!w.transcriptLayout && !on) return;
        w.model.note(sec(now), on ? (spans.isEmpty() ? "Transcription on at " : "Transcription on again at ") + hms(now)
                : "Transcription off at " + hms(now) + (w.setup.audio.recording() ? " · the call's audio is still recorded" : ""), false);
    }

    /** The stretches transcribed, in seconds on the call clock, closed at {@code end}. */
    List<double[]> spans(double end) {
        return spans.stream().map(s -> new double[]{s[0], Math.min(s[1], end)}).toList();
    }

    String hmsAt(double sec) { return hms(w.zero() + Math.round(sec * 1000)); }

    /** Transcribed for only part of the call: worth the strip. */
    boolean partial(double end) {
        var s = spans(end);
        return s.size() > 1 || s.size() == 1 && (s.getFirst()[0] > 3 || end - s.getFirst()[1] > 3);
    }
}
