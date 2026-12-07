package chatsgate.whatsappfx.daemon.call;

/** whatsappfx as it is today: a call is seen and can be declined, and is answered or placed on the phone. */
public final class NoCallEngine implements CallControl {

    public static final NoCallEngine INSTANCE = new NoCallEngine();

    private NoCallEngine() {}

    @Override public boolean canAnswer() { return false; }
    @Override public boolean canPlace() { return false; }

    @Override
    public CallSession answer(String chat, String callId, boolean video) {
        throw new UnsupportedOperationException("this build has no call engine: answer on the phone");
    }

    @Override
    public CallSession place(String chat, boolean video) {
        throw new UnsupportedOperationException("this build has no call engine: call from the phone");
    }
}
