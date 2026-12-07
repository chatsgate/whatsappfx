package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.CallSessionBase;
import chatsgate.whatsappfx.daemon.call.PcmDirection;

/** A call the test drives by hand: active at once, frames given with their arrival time, ended when told. */
final class FakeSession extends CallSessionBase {

    FakeSession(String callId) {
        super(callId, "15550002222@s.whatsapp.net", false, CallPhase.ACTIVE);
    }

    void frames(PcmDirection d, int from, int to, long base) {
        for (var i = from; i < to; i++) tap(d, new short[960], base + (i + 1) * 60_000_000L);
    }

    void end() { phase(CallPhase.ENDED, "test over"); }

    @Override public void hangup() { end(); }
}
