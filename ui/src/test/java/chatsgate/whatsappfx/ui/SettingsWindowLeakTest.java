package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A closed Settings window is let go, on whichever section it was (PRP 001H). */
class SettingsWindowLeakTest {

    @Test
    void closed() throws Exception {
        assumeTrue(headless(), "windows are opened: only with -Pheadless");
        start();
        var hub = PreviewData.open().all().get(0);
        hub.config.transcriptionKeysFolder("no-keys"); // never the real keys folder
        var leaks = new Leaks();
        for (var i = 0; i < TIMES; i++) {
            var section = SettingsWindow.Section.values()[i % SettingsWindow.Section.values().length];
            fx(() -> {
                SettingsWindow.show(hub);
                var w = SettingsWindow.window(hub);
                w.choose(section);
                for (var o : List.of(w, w.stage, w.stage.getScene())) leaks.watch(o);
                return null;
            });
            Thread.sleep(150);
            fx(() -> { SettingsWindow.window(hub).stage.hide(); return null; });
        }
        assertEquals(Map.of(), leaks.held());
    }
}
