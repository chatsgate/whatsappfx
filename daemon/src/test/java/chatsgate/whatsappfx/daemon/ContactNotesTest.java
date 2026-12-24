package chatsgate.whatsappfx.daemon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ContactNotesTest {

    static final String PN = "15550100001@s.whatsapp.net", LID = "900000000001@lid";

    @TempDir Path dir;

    @Test
    void aNoteIsKeptAndMovesToTheNumberOnceItIsKnown() throws Exception {
        var f = dir.resolve("a/notes.json");
        new ContactNotes(f).set("met in spring\nlikes tea ", null, LID);
        assertEquals("met in spring\nlikes tea", new ContactNotes(f).of(PN, LID));
        new ContactNotes(f).set("moved", PN, LID);
        assertEquals("moved", new ContactNotes(f).of(PN));
        assertEquals("", new ContactNotes(f).of(LID));
        new ContactNotes(f).set("  ", PN, LID);
        assertEquals("", new ContactNotes(f).of(PN, LID));
    }

    @Test
    void aFileThatCannotBeReadIsNotWrittenOver() throws Exception {
        var f = dir.resolve("notes.json");
        Files.writeString(f, "{ broken");
        var n = new ContactNotes(f);
        assertEquals("", n.of(PN));
        assertThrows(IOException.class, () -> n.set("new", PN));
        assertEquals("{ broken", Files.readString(f));
    }

    @Test
    void aContactNameIsCleanedOrRefused() {
        assertEquals("Asha Example", Contacts.clean("  Asha \t Example\n"));
        assertThrows(IllegalArgumentException.class, () -> Contacts.clean("  "));
        assertThrows(IllegalArgumentException.class, () -> Contacts.clean("x".repeat(101)));
    }
}
