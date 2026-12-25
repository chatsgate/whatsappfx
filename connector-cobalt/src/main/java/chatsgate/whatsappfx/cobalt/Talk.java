package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.wire.linked.call.Call;
import com.google.gson.JsonObject;

import java.io.IOException;

/** One call between two people that rings here, or was answered or placed here; and what the app is told of it (callengine.go). */
final class Talk {
    final String id, chat;
    final boolean placed, video;

    private final Out out;
    volatile CallSound sound;
    volatile Call call;
    volatile boolean taken, readied, muted, rings, accepted, flowing, otherMuted, over;
    private volatile String why = "";
    private volatile long whyAt;
    private String last = "";

    Talk(Out out, String id, String chat, boolean placed, boolean video) {
        this.out = out;
        this.id = id;
        this.chat = chat;
        this.placed = taken = placed;
        this.video = video;
    }

    /** A call placed here rings until the other side picks up; one that was picked up connects until the other side is heard. */
    String state() {
        if (over) return "ended";
        if (placed && !accepted) return rings ? "ringing" : "calling";
        if (!taken) return "ringing";
        return flowing ? "active" : "connecting";
    }

    /** Whether the other side has a device in the call that can be told something. */
    boolean pickedUp() { return placed ? accepted : taken; }

    CallSound open(Runnable onVoice) throws IOException { return sound = new CallSound(onVoice); }

    /** The word for the end that the other side's stanza gave; the engine's own end follows it at once, if it is one. */
    void because(String reason) {
        why = reason;
        whyAt = System.nanoTime();
    }

    String because() { return System.nanoTime() - whyAt < 2_000_000_000L ? why : ""; }

    /** Tells the app when the state is a new one, or when there is news to go with it. */
    synchronized String tell(JsonObject news) {
        var now = state();
        var changed = !now.equals(last);
        if (now.equals("ended") || !changed && news == null) return "";
        last = now;
        var told = told(now);
        if (news != null) news.entrySet().forEach(each -> told.add(each.getKey(), each.getValue()));
        out.event("callstate", told);
        return changed ? now : "";
    }

    /** Ends it here; false when it had ended before. */
    synchronized boolean end(String reason) {
        if (over) return false;
        over = true;
        if (sound != null) sound.shutdown();
        var told = told("ended");
        if (!reason.isEmpty()) told.addProperty("reason", reason);
        out.event("callstate", told);
        return true;
    }

    JsonObject told(String state) {
        return Out.of("callId", id, "chat", chat, "direction", placed ? "out" : "in", "state", state, "taken", taken, "video", video);
    }

    /** The answer to the app that took or placed it: where its sound is. */
    JsonObject opened() {
        var answer = told(state());
        answer.addProperty("audioPort", sound.port());
        answer.addProperty("audioToken", sound.token);
        answer.addProperty("audioFormat", "s16le 16000 Hz mono, 960-sample frames");
        return answer;
    }
}
