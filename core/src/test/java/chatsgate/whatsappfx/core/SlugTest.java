package chatsgate.whatsappfx.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlugTest {

    @Test
    void aFileNameCannotHideItsKind() {
        assertEquals("invoice_fdp.exe", Slug.file("invoice" + (char) 0x202E + "fdp.exe", 60));
        assertEquals("a_b.pdf", Slug.file("a" + (char) 0x200B + "b.pdf", 60));
        var joined = "x" + (char) 0x200D + "y.pdf";
        assertEquals(joined, Slug.file(joined, 60), "joiners belong to scripts and emoji");
    }
}
