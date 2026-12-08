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
}
