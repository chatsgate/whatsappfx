package chatsgate.whatsappfx.daemon.call;

/** Where a call of ours stands. An incoming call rings on its card; once answered here it starts at CONNECTING. */
public enum CallPhase {
    CALLING, RINGING, CONNECTING, ACTIVE, ENDED;

    public boolean live() {
        return this != ENDED;
    }
}
