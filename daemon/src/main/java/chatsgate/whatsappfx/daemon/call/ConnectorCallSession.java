package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.CallPhase.*;

/**
 * One call of {@link ConnectorCallEngine}. Its phase follows the connector's {@code callstate} events and never moves back, so an
 * event that overtakes another does no harm. The sound devices open only once the call is connecting (answered here, or picked up
 * by the other side), never while it rings, and close the moment it ends.
 */
final class ConnectorCallSession extends CallSessionBase {

    final ConnectorCallEngine engine;
    /** The other side as the connector knows it (null when it did not say): what decides about the WAV test ports and the test folder. */
    final String peer;
    final int audioPort;
    final String audioToken;
    final AtomicBoolean audioOpened = new AtomicBoolean();
    volatile CallAudio audio;
    volatile boolean peerMuted;
    /** What the connector last said about its side of the sound, for the sound check in the log; null before it said anything. */
    volatile String connectorSound;

    ConnectorCallSession(ConnectorCallEngine engine, String callId, String chat, String peer, CallPhase first, int audioPort, String audioToken) {
        super(callId, chat, false, first);
        this.engine = engine;
        this.peer = peer;
        this.audioPort = audioPort;
        this.audioToken = audioToken;
    }

    @Override public String peer() { return peer; }

    /** The other side has muted their microphone (as far as their app tells WhatsApp). */
    public boolean peerMuted() { return peerMuted; }

    synchronized void apply(JsonObject d) {
        var sound = Json.str(d, "sound");
        if (sound != null) connectorSound = sound;
        var pm = Json.bool(d, "peerMuted");
        if (pm != null && pm != peerMuted) {
            peerMuted = pm;
            log(pm ? "the other side muted" : "the other side unmuted");
            changed();
        }
        var next = phaseOf(Json.str(d, "state"));
        if (next == null || next.ordinal() < phase.ordinal()) return;
        if (next == ENDED) {
            end(Json.str(d, "reason"));
            return;
        }
        if (phase(next, null)) log(next.name().toLowerCase(Locale.ROOT));
        if (next == CONNECTING || next == ACTIVE) Thread.ofVirtual().name("call-audio-" + callId).start(this::openAudio);
    }

    void log(String what) {
        Log.info("call " + callId + " (" + engine.account + "): " + what);
    }

    static CallPhase phaseOf(String state) {
        return switch (state == null ? "" : state) {
            case "calling" -> CALLING;
            case "ringing" -> RINGING;
            case "connecting", "waiting" -> CONNECTING;
            case "active" -> ACTIVE;
            case "ended" -> ENDED;
            default -> null;
        };
    }

    @Override
    public void hangup() {
        if (!phase.live()) return;
        end("hung up here");
        engine.async("call.hangup", Map.of("callId", callId));
    }

    @Override
    public void mute(boolean on) {
        var was = muted;
        super.mute(on);
        if (muted == was) return;
        log(on ? "muted here" : "unmuted here");
        engine.async("call.mute", Map.of("callId", callId, "on", on));
    }

    @Override
    public void deviceChosen(boolean microphone) {
        var a = audio;
        if (a != null) a.reopen(microphone, false);
    }

    void end(String reason) {
        var a = audio;
        if (a != null) a.stop();
        engine.warm.cool(callId);
        var why = reason == null || reason.isBlank() ? "ended" : reason;
        if (phase(ENDED, why)) log("ended: " + why);
    }

    void openAudio() {
        if (!phase.live() || !audioOpened.compareAndSet(false, true)) return;
        try {
            audio = CallAudio.start(this, engine.devices, engine.warm.take(callId), audioPort, audioToken);
            if (!phase.live()) audio.stop();
        } catch (Exception e) {
            var why = e.getMessage() == null ? e.toString() : e.getMessage();
            Log.warn("call " + callId + ": the call's sound connection did not open: " + why);
            if (phase.live()) {
                end("the call's sound connection did not open: " + why);
                engine.async("call.hangup", Map.of("callId", callId));
            }
        }
    }

    /** A frame on its way out (after mute) or in, for the taps. Copied into samples only when someone is listening. */
    void frame(PcmDirection direction, byte[] pcm) {
        if (taps.isEmpty()) return;
        var samples = new short[pcm.length / 2];
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
        tap(direction, samples, System.nanoTime());
    }
}
