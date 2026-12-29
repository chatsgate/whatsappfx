package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.wire.Problems;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class BugReportsTest {

    @Test
    void nothingWrongSendsNothing() {
        assertNull(BugReports.report("x", List.of()));
    }

    @Test
    void aReportCarriesTheCountsAndTheInstallId() {
        var body = BugReports.report("abc", List.of(new Problems.Problem("WARN", "connector exited", 3, "2026-02-01", "2026-02-02", Set.of("1.0.0"))));
        assertTrue(body.contains("\"install\":\"abc\""), body);
        assertTrue(body.contains("\"what\":\"connector exited\""), body);
        assertTrue(body.contains("\"count\":3"), body);
    }

    @Test
    void theInstallIdIsMadeOnce(@TempDir Path run) throws IOException {
        var first = BugReports.installId(run);
        assertTrue(first.matches("[0-9a-f]{32}"), first);
        assertEquals(first, BugReports.installId(run));
    }
}
