package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.IndexDb;
import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.core.model.WaMessage;
import org.junit.jupiter.api.Test;

import module java.base;

import static datapotter.arcadedbhelper.Query.query;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The journal row of a recording, through the real ingest into a scratch index (WHATSAPPFX_HOME is the test home): an audio
 * attachment already filed while the file is there, "deleted" with no file once the privacy deletion removed it.
 */
class CallRowIndexTest {

    @Test
    void recordedRowIsAFiledAudioAttachmentUntilTheAudioIsDeleted() throws Exception {
        var dir = Files.createTempDirectory("row");
        var audio = Files.write(dir.resolve("20261206_1200_ABCD1234_call-Asha.opus"), new byte[]{1, 2, 3});
        var rec = new Recording().callId("ROWTEST1ABCD1234").account("rowtest").chat("15550002222@s.whatsapp.net").contact("Asha")
                .startedAt(1_765_000_000L).seconds(12.0).stem("20261206_1200_ABCD1234_call-Asha").audioType("audio/ogg").local(audio.toString());
        var db = IndexDb.open().db();
        var ingest = new Ingest("rowtest", new Journal("rowtest"), db);
        ingest.message(CallFiling.row(rec));
        var key = WaMessage.keyOf("rowtest", rec.chat(), "call-ROWTEST1ABCD1234-recorded");
        var row = query(db, WaMessage.TYPEDEF).eq(WaMessage.$key, key).firstOrNull();
        assertEquals("call", row.type());
        assertEquals("audio", row.mediaKind());
        assertEquals("done", row.mediaState());
        assertEquals(audio.toString(), row.localPath());

        var again = AudioDeletion.delete(dir, rec);
        ingest.message(again);
        ingest.message(AudioDeletion.deletedRow(rec));
        row = query(db, WaMessage.TYPEDEF).eq(WaMessage.$key, key).firstOrNull();
        assertEquals("deleted", row.mediaState());
        assertNull(row.localPath());
        assertNull(row.mediaKind(), "no attachment to open any more");
        assertNotNull(query(db, WaMessage.TYPEDEF).eq(WaMessage.$key, WaMessage.keyOf("rowtest", rec.chat(), "call-ROWTEST1ABCD1234-audiodeleted")).firstOrNull());
    }
}
