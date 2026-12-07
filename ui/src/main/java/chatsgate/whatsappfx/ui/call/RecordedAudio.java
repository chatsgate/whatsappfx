package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.call.CallSession;
import chatsgate.whatsappfx.daemon.record.AudioDeletion;
import chatsgate.whatsappfx.daemon.record.Recording;
import chatsgate.whatsappfx.daemon.record.Recordings;

import java.nio.file.Path;

/** The recording of a call of this run ({@link Recordings}), deleted the way whatsappcli's call-audio delete does it. */
final class RecordedAudio implements CallAudio {

    final Hub hub;
    final CallSession session;

    RecordedAudio(Hub hub, CallSession session) {
        this.hub = hub;
        this.session = session;
    }

    Recording rec() { return Recordings.ofThisRun(session.callId(), session.chat()); }

    @Override public boolean recording() { return hub.config.callAudioRecord() && rec() != null; }

    @Override
    public String file() {
        var r = rec();
        if (r == null || r.deleted()) return null;
        var p = r.drive() != null ? r.drive() : r.local();
        return p == null ? null : Path.of(p).getFileName().toString();
    }

    @Override public boolean deleted() { return rec() != null && rec().deleted(); }

    @Override
    public boolean delete() {
        var r = rec();
        if (r == null || r.deleted() || file() == null) return false;
        var row = AudioDeletion.delete(Recordings.folder(), r);
        hub.ingest.message(row);
        hub.ingest.message(AudioDeletion.deletedRow(r));
        return true;
    }
}
