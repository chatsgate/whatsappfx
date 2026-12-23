package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DraftsTest {

    static final String ANNA = "15550100001@s.whatsapp.net", BEN = "15550100002@s.whatsapp.net";

    @Test
    void aDraftBelongsToItsChatAndNumber() {
        Drafts.keep("one", ANNA, "half a line", List.of(Path.of("a.png")));
        assertNull(Drafts.take("one", BEN));
        assertNull(Drafts.take("two", ANNA));
        var d = Drafts.take("one", ANNA);
        assertEquals("half a line", d.text());
        assertEquals(1, d.files().size());
        assertNull(Drafts.take("one", ANNA), "handed over once");
        Drafts.keep("one", ANNA, "x", List.of());
        Drafts.keep("one", ANNA, null, List.of());
        assertNull(Drafts.take("one", ANNA), "emptied by the person");
        Drafts.keep("one", BEN, "newer", List.of());
        Drafts.back("one", BEN, "failed");
        assertEquals("newer", Drafts.take("one", BEN).text());
    }
}
