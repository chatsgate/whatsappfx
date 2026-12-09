package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class FreezeWatchTest {

    @TempDir Path dir;

    @Test
    void writesOnceWhenThePingIsNotAnsweredAndAgainOnlyAfterItWasAnswered() throws Exception {
        var held = new ArrayList<Runnable>();
        var seen = new ArrayList<Path>();
        var watch = new FreezeWatch(held::add, dir, seen::add);
        for (var i = 0; i < 6; i++) watch.tick();
        assertEquals(1, seen.size());
        assertTrue(Files.readString(seen.getFirst()).contains("at "));
        held.removeFirst().run();
        watch.tick();
        assertEquals(1, held.size());
    }

    @Test
    void anAnsweredPingWritesNothing() throws Exception {
        var seen = new ArrayList<Path>();
        var watch = new FreezeWatch(Runnable::run, dir, seen::add);
        for (var i = 0; i < 6; i++) watch.tick();
        assertTrue(seen.isEmpty());
    }

    @Test
    void keepsThreeFiles() throws Exception {
        for (var i = 1; i <= 5; i++) Files.writeString(dir.resolve("freeze-2000010" + i + "-000000.txt"), "x");
        new FreezeWatch(Runnable::run, dir, p -> {}).dump();
        try (var s = Files.list(dir)) { assertEquals(3, s.count()); }
    }
}
