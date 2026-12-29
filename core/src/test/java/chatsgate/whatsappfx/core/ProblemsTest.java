package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.Problems;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class ProblemsTest {

    @Test
    void fileNamesDoNotGoIntoAReport() {
        assertEquals("journal line not readable in <file> at N", Problems.sendable("journal line not readable in status-1f3.ndjson at 7"));
        assertEquals("not filed <file> at Verbs.apply:12", Problems.sendable("not filed Ann-bill.pdf at Verbs.apply:12"));
    }

    @Test
    void theNewestFreezeGivesItsCodeLinesOnly(@TempDir Path run) throws IOException {
        assertNull(Problems.lastFreeze(run));
        Files.writeString(run.resolve("freeze-20260201-101010.txt"), "\"wa-x\" RUNNABLE\n    at x.Y.z(Y.java:1)\n\"JavaFX Application Thread\" RUNNABLE\n    at app//javafx.scene.Node.a(Node.java:1)\n    at app//chatsgate.whatsappfx.ui.B.c(B.java:2)\n\"other\" WAITING\n");
        var p = Problems.lastFreeze(run);
        assertEquals("FREEZE", p.level());
        assertEquals("2026-02-01", p.last());
        assertTrue(p.what().startsWith("javafx.scene.Node.a(Node.java:1) < "), p.what());
        assertFalse(p.what().contains("x.Y.z"), p.what());
    }

    @Test
    void aReportThatLeavesThePcDropsWhatAnExceptionSaid() {
        var out = Problems.sendable("chat window send failed: no such person Ann :: java.io.IOException: Ann is gone at Verbs.apply:12 from Hub.send:3");
        assertEquals("chat window send failed [IOException] at Verbs.apply:12 from Hub.send:3", out);
    }

    @Test
    void groupsByShapeAndTellsTheVersion() {
        var found = Problems.group(List.of(
                "2026-01-01 10:00:00 WARN  too old to be counted",
                "2026-02-01 10:00:00 INFO  started WhatsappFx 1.2.0, Windows 11 amd64",
                "2026-02-01 10:00:01 WARN  journal of 15550001111@s.whatsapp.net not read: null",
                "    at a.line.of.a.trace(X.java:1)",
                "2026-02-02 10:00:01 WARN  journal of 15550002222@s.whatsapp.net not read: null",
                "2026-02-02 10:00:02 ERROR uncaught in thread x :: java.io.IOException: C:\\Users\\someone\\a.txt"), LocalDate.of(2026, 2, 1), Problems::mask);
        assertEquals(2, found.size());
        assertEquals("journal of <id> not read: null", found.getFirst().what());
        assertEquals(2, found.getFirst().count());
        assertEquals("2026-02-02", found.getFirst().last());
        assertEquals(Set.of("1.2.0"), found.getFirst().versions());
        assertFalse(found.get(1).what().contains("someone"));
    }

    @Test
    void namesNumbersAndIdsDoNotComeThrough() {
        var out = Problems.mask("number default (Home (old), +15550001111) did not start: no speaker named 'Ann buds', call 00B4E75EE007FFCD at +15550001111");
        for (var secret : List.of("Home", "old", "555", "Ann", "00B4")) assertFalse(out.contains(secret), out);
        assertEquals("WhatsappFx has N numbers: <..>", Problems.mask("WhatsappFx has 2 numbers: default (A), work (B). Say which"));
        assertEquals("no speaker; there are: <..>", Problems.mask("no speaker; there are: system default | Ann buds"));
    }

    @Test
    void aFullLogMovesOnAndTheOldestIsDropped(@TempDir Path dir) throws IOException {
        var log = dir.resolve("wa.log");
        for (var i = 1; i <= 5; i++) {
            Files.writeString(log, "run " + i);
            Log.rotate(log, 1);
        }
        assertFalse(Files.exists(log));
        assertEquals("run 5", Files.readString(dir.resolve("wa.1.log")));
        assertEquals("run 3", Files.readString(dir.resolve("wa.3.log")));
        assertFalse(Files.exists(dir.resolve("wa.4.log")));
    }
}
