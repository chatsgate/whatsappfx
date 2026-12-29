package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.CallPhase.*;

/** What every engine's call shares: the phase (ENDED is final), mute, the change listeners and the audio taps. */
public abstract class CallSessionBase implements CallSession {

    final String callId, chat;
    final boolean video;
    final List<Consumer<CallSession>> listeners = new CopyOnWriteArrayList<>();
    final List<PcmTap> taps = new CopyOnWriteArrayList<>();
    volatile CallPhase phase;
    volatile String endReason;
    volatile long activeSince;
    volatile boolean muted, noMicrophone, noSpeaker;
    volatile String soundNotice, otherDevice, echoHint;

    static final String ECHO_HINT = "Speakers may echo: use headphones";

    protected CallSessionBase(String callId, String chat, boolean video, CallPhase first) {
        this.callId = callId;
        this.chat = chat;
        this.video = video;
        this.phase = first;
    }

    @Override public String callId() { return callId; }
    @Override public String chat() { return chat; }
    @Override public boolean video() { return video; }
    @Override public CallPhase phase() { return phase; }
    @Override public String endReason() { return endReason; }
    @Override public long activeSince() { return activeSince; }
    @Override public boolean muted() { return muted; }
    @Override public String soundNotice() { return soundNotice; }
    @Override public String otherDevice() { return otherDevice; }
    @Override public String echoHint() { return echoHint; }
    @Override public boolean noMicrophone() { return noMicrophone; }
    @Override public boolean noSpeaker() { return noSpeaker; }
    @Override public void onChange(Consumer<CallSession> listener) { listeners.add(listener); }
    @Override public void offChange(Consumer<CallSession> listener) { listeners.remove(listener); }
    @Override public void addTap(PcmTap tap) { taps.add(tap); }
    @Override public void removeTap(PcmTap tap) { taps.remove(tap); }

    @Override
    public void mute(boolean on) {
        if (muted == on || !phase.live()) return;
        muted = on;
        changed();
    }

    /** Moves to {@code next}; returns false when already there or already ended. {@code reason} counts only for ENDED. */
    protected boolean phase(CallPhase next, String reason) {
        synchronized (this) {
            if (phase == ENDED || phase == next) return false;
            phase = next;
            if (next == ACTIVE) activeSince = System.currentTimeMillis();
            if (next == ENDED) endReason = reason;
        }
        changed();
        return true;
    }

    /** The devices the call's sound opened on: a stand-in for one that would not open, or another device than asked for, is told. */
    void sound(PcmPort mic, PcmPort speaker) {
        noMicrophone = mic instanceof NoDevice;
        noSpeaker = speaker instanceof NoDevice;
        var notes = Stream.of(mic.notice(), speaker.notice()).filter(Objects::nonNull).toList();
        var other = Stream.of(mic, speaker).filter(p -> !(p instanceof NoDevice)).map(PcmPort::notice).filter(Objects::nonNull).toList();
        otherDevice = other.isEmpty() ? null : String.join("\n", other);
        soundNotice = notes.isEmpty() ? null : String.join("\n", notes);
        echoHint = speaker.loudspeaker() && !(mic instanceof NoDevice) ? ECHO_HINT : null;
        changed();
    }

    protected void tap(PcmDirection direction, short[] samples, long nanoTime) {
        for (var t : taps) {
            try {
                t.frame(callId, direction, samples, nanoTime);
            } catch (RuntimeException e) {
                taps.remove(t);
                Log.warn("call audio tap dropped after it failed: " + e);
            }
        }
    }

    void changed() {
        for (var l : listeners) {
            try {
                l.accept(this);
            } catch (RuntimeException e) {
                Log.warn("call listener failed: " + e);
            }
        }
    }
}
