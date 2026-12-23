package chatsgate.whatsappfx.daemon.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class HeapWatchTest {

    @TempDir Path dir;

    /** The object of the made-up leak: its class name must be in the file, its text must not. */
    record Leaked(byte[] room, String text) {}

    @Test
    void aHeapThatFillsUpIsWrittenDownBeforeItRunsOut() throws Exception {
        var p = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-Xmx64m", "-XX:+UseG1GC", "-cp", System.getProperty("java.class.path"),
                HeapWatchTest.class.getName(), dir.toString()).redirectErrorStream(true).redirectOutput(dir.resolve("out.log").toFile());
        p.environment().put("WHATSAPPFX_HOME", dir.resolve("home").toString());
        var run = p.start();
        try {
            assertTrue(run.waitFor(90, TimeUnit.SECONDS), "the filled program did not end");
        } finally {
            run.destroyForcibly();
        }
        assertEquals(0, run.exitValue(), Files.readString(dir.resolve("out.log")));
        try (var s = Files.list(dir)) {
            var file = s.filter(f -> f.getFileName().toString().startsWith("memory-")).findFirst().orElseThrow();
            var text = Files.readString(file);
            assertTrue(text.contains("HeapWatchTest$Leaked"), text);
            assertFalse(text.contains("private words"), text);
        }
    }

    @Test
    void onlyTheLastFilesAreKept() throws Exception {
        var watch = new HeapWatch(dir, () -> {});
        for (var i = 0; i < HeapWatch.KEEP + 2; i++) { watch.write(); Thread.sleep(5); }
        try (var s = Files.list(dir)) { assertEquals(HeapWatch.KEEP, s.count()); }
    }

    /** Fills its heap slowly until the file is there: exit 0; out of memory before that: 1. */
    public static void main(String[] args) throws Exception {
        var written = new java.util.concurrent.CountDownLatch(1);
        new HeapWatch(Path.of(args[0]), written::countDown).listen();
        List<Leaked> kept = new ArrayList<>();
        try {
            while (!written.await(kept.size() > 5000 ? 20 : 1, TimeUnit.MILLISECONDS)) kept.add(new Leaked(new byte[10_000], "private words " + kept.size()));
        } catch (OutOfMemoryError e) {
            kept.clear();
            System.exit(1);
        }
        System.exit(0);
    }
}
