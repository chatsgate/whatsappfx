package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.transcribe.LineState;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;

import module java.base;

/**
 * What the window holds of a call's transcript: every line by id (the same id comes again as it changes), the window's own notes,
 * and the person's corrections with their undo. The machine's text is never overwritten by a correction, and a later better text
 * never overwrites a correction. FX thread only.
 */
final class TranscriptModel {

    static final double ECHO_LIKENESS = 0.6, ECHO_NEAR_S = 1.5;
    static final int ECHO_MIN_WORDS = 3;
    static final long CHANGED_SHOW_MS = 4000;

    final Map<String, CallLine> lines = new LinkedHashMap<>();
    final List<Note> notes = new ArrayList<>();
    final Deque<String[]> undo = new ArrayDeque<>();
    final String contact;
    int noted;
    boolean echoNoted;

    TranscriptModel(String contact) { this.contact = contact; }

    CallLine apply(TranscriptLine t, long nowMs) {
        var l = lines.get(t.id());
        var fresh = l == null;
        if (fresh) lines.put(t.id(), l = new CallLine(t));
        var was = l.line;
        l.line = t;
        if (t.state() == LineState.FINAL && (fresh || was.state() == LineState.PARTIAL)) l.finalAt = nowMs;
        if (t.state() == LineState.ENHANCED && !fresh && (was.state() != LineState.ENHANCED || !Objects.equals(was.text(), t.text()))) {
            l.changed = Words.changed(t.original(), t.text());
            l.changedUntil = l.changed.isEmpty() ? 0 : nowMs + CHANGED_SHOW_MS;
        }
        echo(l);
        if (!echoNoted) lines.values().stream().filter(e -> e.echo() && !e.partial()).findFirst().ifPresent(e -> {
            echoNoted = true;
            note(e.end() + 0.01, "Your microphone also picks up " + contact + "'s voice (a speaker, no headphones): those lines are dimmed and marked echo.", false);
        });
        return l;
    }

    /** A line of this PC's microphone that repeats what the other side said a moment before: their voice from the speaker. */
    void echo(CallLine l) {
        if (l.me()) l.echoOf = sourceOf(l);
        else for (var m : lines.values()) if (m.me() && Math.abs(m.start() - l.start()) <= ECHO_NEAR_S && (m.echoOf == null || m.echoOf.equals(l.id()))) m.echoOf = sourceOf(m);
    }

    String sourceOf(CallLine mine) {
        var heard = Words.normed(mine.machine());
        if (heard.size() < ECHO_MIN_WORDS) return null;
        for (var o : lines.values()) {
            if (o.me() || Math.abs(o.start() - mine.start()) > ECHO_NEAR_S) continue;
            var theirs = Words.normed(o.machine());
            if (theirs.size() >= ECHO_MIN_WORDS && Words.lcs(theirs, heard).size() >= ECHO_LIKENESS * heard.size()) return o.id();
        }
        return null;
    }

    Note note(double at, String text, boolean warn) {
        var n = new Note("n" + ++noted, at, text, warn);
        notes.add(n);
        return n;
    }

    /** The person's text for a line; the same as the machine's takes the correction away. Undo with {@link #undo()}. */
    void correct(String id, String text) {
        var l = lines.get(id);
        if (l == null) return;
        undo.push(new String[]{id, l.corrected});
        var t = text.strip();
        l.corrected = t.isEmpty() || t.equals(l.machine()) ? null : t;
    }

    /** The id of the line whose last correction was taken back, or null. */
    String undo() {
        var u = undo.poll();
        if (u == null || !lines.containsKey(u[0])) return null;
        lines.get(u[0]).corrected = u[1];
        return u[0];
    }

    List<CallLine> ordered() { return lines.values().stream().sorted(Comparator.comparingDouble(CallLine::start)).toList(); }

    /** Lines a person can read back and correct: finished, not echoes. */
    List<CallLine> settled() { return ordered().stream().filter(l -> !l.partial() && !l.echo()).toList(); }

    Map<String, String> corrections() {
        var out = new LinkedHashMap<String, String>();
        for (var l : ordered()) if (l.corrected()) out.put(l.id(), l.corrected);
        return out;
    }
}
