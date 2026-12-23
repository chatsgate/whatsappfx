package chatsgate.whatsappfx.ui.open;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpenerTest {

    @Test
    void theKindIsTheExtension() {
        assertEquals("m4a", Opener.extension(Path.of("calls", "A Call.M4A")));
        assertEquals("", Opener.extension(Path.of("calls", "README")));
    }

    @Test
    void aMacApplicationGoesThroughOpen() {
        var f = Path.of("t.md").toAbsolutePath();
        assertEquals(List.of("open", "-a", "/Applications/Editor.app", f.toString()), Opener.command(true, "/Applications/Editor.app", f));
        assertEquals(List.of("player.exe", f.toString()), Opener.command(false, "player.exe", f));
        assertEquals(List.of("/usr/local/bin/ed", f.toString()), Opener.command(true, "/usr/local/bin/ed", f));
    }

    @Test
    void theMenuNamesTheProgramWithoutItsEnding() {
        assertEquals("Editor", OpenMenu.name("/Applications/Editor.app"));
    }

    @Test
    void onlyKindsThatCannotRunOpenOnAClick() {
        for (var ok : List.of("a.pdf", "a.JPG", "a.docx", "call.m4a", "x.zip")) assertEquals(true, SafeKinds.opens(Path.of(ok)), ok);
        for (var no : List.of("a.exe", "a.pdf.exe", "a.lnk", "a.js", "a.bat", "a.docm", "a.html", "a.app", "a.jar", "README", "a.scr", "a.command")) assertEquals(false, SafeKinds.opens(Path.of(no)), no);
    }
}
