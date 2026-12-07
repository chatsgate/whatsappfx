package chatsgate.whatsappfx.daemon.call;

/** A call driven by a test: live at once, ended by its hang-up. */
final class TestCall extends CallSessionBase {

    TestCall(String id) { super(id, "15550003333@s.whatsapp.net", false, CallPhase.ACTIVE); }

    @Override public void hangup() { phase(CallPhase.ENDED, "hung up"); }
}
