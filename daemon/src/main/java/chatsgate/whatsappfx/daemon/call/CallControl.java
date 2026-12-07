package chatsgate.whatsappfx.daemon.call;

/** Answers and places calls for one number. Without an engine both are refused and the phone takes the call. */
public interface CallControl {

    boolean canAnswer();

    boolean canPlace();

    CallSession answer(String chat, String callId, boolean video) throws Exception;

    CallSession place(String chat, boolean video) throws Exception;
}
