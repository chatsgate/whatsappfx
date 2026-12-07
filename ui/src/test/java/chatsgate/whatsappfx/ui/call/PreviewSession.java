package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.*;

import module java.base;

/** A call the preview moves by hand: phase, mute and the moment it became active are set directly. */
final class PreviewSession implements CallSession {

    final String id;
    final boolean video;
    final List<Consumer<CallSession>> listeners = new CopyOnWriteArrayList<>();
    final List<PcmTap> taps = new CopyOnWriteArrayList<>();
    volatile CallPhase phase;
    volatile boolean muted;
    volatile long activeSince;
    volatile String reason, soundNotice, otherDevice, echoHint;
    volatile boolean noMicrophone;

    PreviewSession(String id, CallPhase phase, long activeSince, boolean video) {
        this.id = id;
        this.phase = phase;
        this.activeSince = activeSince;
        this.video = video;
    }

    @Override public String callId() { return id; }
    @Override public String chat() { return "15550001111@s.whatsapp.net"; }
    @Override public boolean video() { return video; }
    @Override public CallPhase phase() { return phase; }
    @Override public String endReason() { return reason; }
    @Override public long activeSince() { return activeSince; }
    @Override public boolean muted() { return muted; }
    @Override public String soundNotice() { return soundNotice; }
    @Override public String otherDevice() { return otherDevice; }
    @Override public String echoHint() { return echoHint; }
    @Override public boolean noMicrophone() { return noMicrophone; }
    @Override public void onChange(Consumer<CallSession> l) { listeners.add(l); }
    @Override public void addTap(PcmTap tap) { taps.add(tap); }
    @Override public void removeTap(PcmTap tap) { taps.remove(tap); }

    @Override
    public void mute(boolean on) {
        muted = on;
        changed();
    }

    @Override
    public void hangup() {
        reason = "hung up here";
        phase(CallPhase.ENDED);
    }

    void sound(String notice, boolean noMic) {
        soundNotice = notice;
        noMicrophone = noMic;
        changed();
    }

    void phase(CallPhase p) {
        phase = p;
        changed();
    }

    void changed() { listeners.forEach(l -> l.accept(this)); }
}
