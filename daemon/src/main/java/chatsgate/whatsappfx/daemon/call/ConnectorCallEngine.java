package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

/**
 * Calls through the connector's own engine (meowcaller, in Go): the connector does the signalling, the keys, the relay and the
 * codec; this side owns the microphone and the speaker ({@link CallAudio}), mute, and the taps. One per number.
 *
 * <p>The connector reports each call's progress as {@code callstate} events. One can arrive before the reply of the verb that
 * started the call has been turned into a session, so the latest of those is held until the session exists.
 */
public final class ConnectorCallEngine implements CallControl {

    static final Map<String, ConnectorCallEngine> BY_ACCOUNT = new ConcurrentHashMap<>();

    final String account;
    final ConnectorVerbs verbs;
    final Supplier<String> state;
    final SoundDevices devices;
    final WarmSpeakers warm;
    final Consumer<CallSession> shown;
    final Map<String, ConnectorCallSession> sessions = new ConcurrentHashMap<>();
    final Map<String, JsonObject> early = new ConcurrentHashMap<>();
    final Map<String, String> ringing = new ConcurrentHashMap<>();

    ConnectorCallEngine(String account, ConnectorVerbs verbs, Supplier<String> state, SoundDevices devices, Consumer<CallSession> shown) {
        this.account = account;
        this.verbs = verbs;
        this.state = state;
        this.devices = devices;
        warm = new WarmSpeakers(devices);
        this.shown = shown;
    }

    static ConnectorCallEngine of(Hub hub) {
        return BY_ACCOUNT.computeIfAbsent(hub.account, k -> new ConnectorCallEngine(k, ConnectorVerbs.of(hub.connector), hub::callsState,
                WavDevices.of(hub.config.callMicWav(), hub.config.callSpeakerWav(), k, peer -> OwnNumbers.of(hub.accounts).test(peer) || QuietTest.covers(hub, peer),
                        new JavaSound(hub.config::callMicrophone, hub.config::callSpeaker), hub.config::quietTest),
                hub::callStarted));
    }

    /** Only once the connector has said it carries calls: started with calls on, and its hook into whatsmeow in place. */
    @Override public boolean canAnswer() { return "live".equals(state.get()); }
    @Override public boolean canPlace() { return canAnswer(); }

    @Override
    public CallSession answer(String chat, String callId, boolean video) throws Exception {
        voiceOnly(video);
        return open(verbs.call("call.accept", Map.of("callId", callId)), chat, CallPhase.CONNECTING);
    }

    @Override
    public CallSession place(String chat, boolean video) throws Exception {
        voiceOnly(video);
        return open(verbs.call("call.place", Map.of("to", chat, "video", false)), chat, CallPhase.CALLING);
    }

    /** The other side of a call ringing here, as the connector named it; null when no such call rings. */
    public String ringingPeer(String callId) {
        return callId == null ? null : ringing.get(callId);
    }

    /** A call answered or placed here and still going, or null. */
    public CallSession find(String callId) {
        return callId == null ? null : sessions.get(callId);
    }

    /**
     * {@code chat} is what the window or the command line named; the other side of the call is what the connector says it is
     * ({@code chat} in its reply), and only that decides about the devices: naming one's own number with a stranger's call id
     * changes nothing.
     */
    ConnectorCallSession open(JsonObject r, String chat, CallPhase first) {
        var id = Json.str(r, "callId");
        var port = Json.num(r, "audioPort");
        if (id == null || port == null) throw new IllegalStateException("the connector's reply has no call id or audio port");
        var s = new ConnectorCallSession(this, id, chat, Json.str(r, "chat"), first, port.intValue(), Json.str(r, "audioToken"));
        s.onChange(x -> { if (!x.phase().live()) sessions.remove(id, s); });
        sessions.put(id, s);
        ringing.remove(id);
        if (first == CallPhase.CALLING) warm.warm(id, s.peer);
        s.apply(r);
        catchUp(id, s);
        shown.accept(s);
        return s;
    }

    void onState(JsonObject d) {
        var id = Json.str(d, "callId");
        if (id == null) return;
        var s = sessions.get(id);
        if (s != null) {
            s.apply(d);
            if (!s.phase().live()) sessions.remove(id, s);
            return;
        }
        if (!Boolean.TRUE.equals(Json.bool(d, "taken"))) { // ringing here, not answered: the call card has it, and its speaker warms up
            var chat = Json.str(d, "chat");
            if ("ringing".equals(Json.str(d, "state")) && chat != null) {
                if (ringing.size() > 64) ringing.clear();
                ringing.put(id, chat);
                if (!chat.endsWith("@g.us")) warm.warm(id, chat);
            }
            if ("ended".equals(Json.str(d, "state"))) {
                ringing.remove(id);
                warm.cool(id);
            }
            return;
        }
        ringing.remove(id);
        if (early.size() > 32) early.clear();
        early.put(id, d);
        var now = sessions.get(id);
        if (now != null) catchUp(id, now);
    }

    void catchUp(String id, ConnectorCallSession s) {
        var held = early.remove(id);
        if (held != null) s.apply(held);
        if (!s.phase().live()) sessions.remove(id, s);
    }

    void async(String cmd, Map<String, Object> args) {
        Thread.ofVirtual().name("call-" + cmd).start(() -> {
            try {
                verbs.call(cmd, args);
            } catch (Exception e) {
                Log.warn("connector " + cmd + " failed: " + e.getMessage());
            }
        });
    }

    static void voiceOnly(boolean video) {
        if (video) throw new UnsupportedOperationException("video calls are not built yet: voice only");
    }
}
