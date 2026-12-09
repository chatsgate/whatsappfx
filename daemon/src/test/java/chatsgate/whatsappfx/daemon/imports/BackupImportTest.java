package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.daemon.Queries;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static chatsgate.whatsappfx.daemon.imports.ImportScratch.*;
import static org.junit.jupiter.api.Assertions.*;

/** A made-up backup filed into a scratch number: what a person and an agent then read, a second run, a dry run, linked files. */
class BackupImportTest {

    static final String ASHA = "15550100001@s.whatsapp.net", RAVI = "15550100002@s.whatsapp.net", MEERA = "90000000000003@lid",
            GROUP = "120363000000000077@g.us";

    @TempDir Path dir;

    @Test
    void aChatReadsAsItDidOnThePhone() throws Exception {
        var s = new ImportScratch(dir, "copy");
        s.feed();
        var chats = Queries.chats(s.db, s.account, null, 100);
        assertEquals(Set.of(ASHA, RAVI, MEERA, GROUP, "15550100004@s.whatsapp.net"), chats.stream().map(c -> c.get("jid")).collect(Collectors.toSet()), "one chat per person, by number, and the labelled one with no message");
        assertEquals("New customer, Follow up", chats.stream().filter(c -> ASHA.equals(c.get("jid"))).findFirst().orElseThrow().get("labels"));
        assertEquals(2, Queries.chats(s.db, s.account, "follow up", 100).size(), "a chat is found by its label");
        assertEquals(1, Queries.messages(s.db, s.account, null, "hi ASHA", null, 10).size(), "a word anywhere");
        assertEquals(2, Queries.media(s.db, s.account, null, "expired", 10).size() + 1, "attachments of every chat");
        assertEquals("Trip planning", chats.stream().filter(c -> GROUP.equals(c.get("jid"))).findFirst().orElseThrow().get("name"));
        var v = s.view(ASHA);
        assertEquals("Hi Asha", row(v, "A2").get("text"));
        assertEquals("🙏", reactions(row(v, "A2")).getFirst().get("emoji"));
        assertEquals(true, row(v, "A6").get("deleted"));
        assertEquals("sender", row(v, "A6").get("deletedBy"));
        assertEquals(true, row(v, "A7").get("edited"));
        assertEquals(true, row(v, "A7").get("starred"));
        assertEquals("expired", row(v, "A8").get("mediaState"), "not in the backup: nothing can fetch it");
        assertEquals("answered", call(row(v, "call-CALL1")).get("outcome"));
        assertEquals(65L, ((Number) call(row(v, "call-CALL1")).get("seconds")).longValue());
        assertNull(row(v, "imp-del-A6"), "the ops fold away");
        assertNull(row(v, "A9"), "a system row is not a message");
        assertNull(row(v, "A10"), "nor an empty row of a type nobody reads");
    }

    @Test
    void aGroupKeepsWhoSaidWhatAndWhoDeleted() throws Exception {
        var s = new ImportScratch(dir, "copy");
        s.feed();
        var v = s.view(GROUP);
        assertEquals(2, reactions(row(v, "G1")).size());
        assertEquals("Which day?", row(v, "G2").get("text"));
        assertEquals("admin", row(v, "G3").get("deletedBy"));
        var ravi = s.view(RAVI);
        assertEquals("video", call(row(ravi, "call-CALL2")).get("media"));
        assertEquals("no-answer", call(row(ravi, "call-CALL2")).get("outcome"));
        assertTrue(String.valueOf(row(ravi, "R3").get("text")).startsWith("call"), "a call the backup has no details of still shows");
    }

    @Test
    void attachmentsAreFiledUnderTheNumberWithTheMessageIdInTheName() throws Exception {
        var s = new ImportScratch(dir, "copy");
        s.feed();
        var a3 = row(s.view(ASHA), "A3");
        assertEquals("done", a3.get("mediaState"));
        var filed = Path.of(String.valueOf(a3.get("localPath")));
        assertTrue(filed.startsWith(s.mediaRoot.resolve("+15550100009")), filed.toString());
        assertTrue(filed.getFileName().toString().contains("_A3_"), "the message id is in the file name");
        assertEquals("stub", Files.readString(filed));
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("stub".getBytes())), a3.get("localSha256"));
        assertEquals("done", row(s.view(ASHA), "A5").get("mediaState"), "a document Drive gave an extension");
    }

    @Test
    void aSecondRunWritesNothingTwice() throws Exception {
        var s = new ImportScratch(dir, "copy");
        s.feed();
        var sizes = s.journalSizes();
        var rows = Queries.messages(s.db, s.account, null, null, null, 1000).size();
        var again = s.feed();
        assertEquals(sizes, s.journalSizes(), "no journal line written again");
        assertEquals(rows, Queries.messages(s.db, s.account, null, null, null, 1000).size());
        assertEquals(again.counts.get("messages"), again.counts.get("alreadyImported"));
        assertNull(again.counts.get("mediaFailed"));
    }

    @Test
    void aDryRunWritesNothingAndLinkLeavesFilesWhereTheyAre() throws Exception {
        var dry = new ImportScratch(dir, "copy");
        dry.req.dryRun(true);
        assertTrue(dry.feed().counts.get("messages") > 20);
        assertTrue(Queries.messages(dry.db, dry.account, null, null, null, 100).isEmpty());
        var link = new ImportScratch(dir, "link");
        link.feed();
        var a3 = row(link.view(ASHA), "A3");
        assertEquals("done", a3.get("mediaState"));
        assertTrue(Path.of(String.valueOf(a3.get("localPath"))).startsWith(link.backup), "linked where the backup holds it");
    }
}
