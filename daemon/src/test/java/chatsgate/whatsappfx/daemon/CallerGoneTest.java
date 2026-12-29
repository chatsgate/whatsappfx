package chatsgate.whatsappfx.daemon;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** A program that ended while its approval was still being asked gets nothing done. */
class CallerGoneTest {

    @Test
    void aRunningProgramGoesOn() {
        assertDoesNotThrow(() -> CallerGate.stillThere(ProcessHandle.current().pid(), "send"));
    }

    @Test
    void anEndedOneIsRefused() throws Exception {
        var child = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-version")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        var pid = child.pid();
        child.waitFor();
        var no = assertThrows(SecurityException.class, () -> CallerGate.stillThere(pid, "send"));
        assertTrue(no.getMessage().contains("nothing was done"), no.getMessage());
    }
}
