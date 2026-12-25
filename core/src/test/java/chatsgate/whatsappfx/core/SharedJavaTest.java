package chatsgate.whatsappfx.core;

import com.google.gson.*;
import org.junit.jupiter.api.*;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** Several numbers in one Java: each looks like a process of its own. Against {@link FakeMany}, a real child with real pipes. */
@Timeout(60)
class SharedJavaTest {

    private static final List<String> LAUNCH = List.of("java", "-Dfile.encoding=UTF-8", "-cp", System.getProperty("java.class.path"), FakeMany.class.getName());
    private final List<Process> all = new ArrayList<>();
    private final Map<Process, BufferedReader> readers = new IdentityHashMap<>();

    private Process open(String number) throws IOException { return open(number, false); }

    private Process open(String number, boolean inside) throws IOException {
        var p = SharedJava.open(LAUNCH, number, List.of("--store", number + ".db"), "key-" + number, inside);
        all.add(p);
        readers.put(p, p.inputReader(StandardCharsets.UTF_8));
        return p;
    }

    private JsonObject next(Process p) throws IOException { return JsonParser.parseString(readers.get(p).readLine()).getAsJsonObject(); }

    private static void ask(Process p, String cmd) throws IOException {
        p.getOutputStream().write(("{\"id\":\"1\",\"cmd\":\"" + cmd + "\"}\n").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void close() throws Exception {
        for (var p : all) p.destroy();
        for (var p : all) if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly().waitFor();
    }

    @Test
    void twoNumbersShareOneProcessAndNothingElse() throws Exception {
        var a = open("a");
        var b = open("b");
        var fromA = next(a).getAsJsonObject("data");
        var fromB = next(b).getAsJsonObject("data");
        assertEquals(fromA.get("pid"), fromB.get("pid"));
        assertEquals("key-a", fromA.get("key").getAsString());
        assertEquals("[\"--store\",\"b.db\"]", fromB.get("args").toString());
        ask(b, "status");
        assertEquals("नमस्ते b", next(b).getAsJsonObject("result").get("text").getAsString());

        ask(a, "shutdown");
        assertTrue(a.waitFor(5, TimeUnit.SECONDS));
        assertEquals(0, a.exitValue());
        assertNull(readers.get(a).readLine(), "its output ends with it");
        assertThrows(IOException.class, () -> ask(a, "status"));
        assertTrue(b.isAlive());
        ask(b, "status");
        assertTrue(next(b).get("ok").getAsBoolean());

        var again = open("a"); // back into the same Java
        assertEquals(fromB.get("pid"), next(again).getAsJsonObject("data").get("pid"));
    }

    /** In the app's own JVM: closed and opened again alone, and one that does not close takes nobody with it. */
    @Test
    void insideTheAppNothingEndsButTheNumber() throws Exception {
        var a = open("a", true);
        var b = open("b", true);
        assertEquals(ProcessHandle.current().pid(), next(a).getAsJsonObject("data").get("pid").getAsLong());
        next(b);
        ask(b, "status");
        assertEquals("नमस्ते b", next(b).getAsJsonObject("result").get("text").getAsString());
        a.destroy();
        assertTrue(a.waitFor(5, TimeUnit.SECONDS));
        assertNull(readers.get(a).readLine());
        a = open("a", true);
        next(a);
        ask(b, "deaf");
        b.destroy();
        assertFalse(b.waitFor(300, TimeUnit.MILLISECONDS));
        b.destroyForcibly();
        assertTrue(b.waitFor(5, TimeUnit.SECONDS));
        ask(a, "status");
        assertTrue(next(a).get("ok").getAsBoolean(), "the other goes on");
        a.destroyForcibly();
    }

    @Test
    void theJavaEndsWithItsLastNumberAndTheNextOneGetsANewOne() throws Exception {
        var a = open("a");
        var pid = next(a).getAsJsonObject("data").get("pid").getAsLong();
        a.destroy();
        assertTrue(a.waitFor(5, TimeUnit.SECONDS));
        ProcessHandle.of(pid).ifPresent(java -> java.onExit().orTimeout(5, TimeUnit.SECONDS).join());
        assertNotEquals(pid, next(open("a")).getAsJsonObject("data").get("pid").getAsLong());
    }

    @Test
    void whenTheJavaDiesEveryNumberEnds() throws Exception {
        var a = open("a");
        var b = open("b");
        next(a);
        next(b);
        ask(a, "die");
        assertEquals(7, a.waitFor());
        assertEquals(7, b.waitFor());
        var back = open("b");
        assertEquals("ready", next(back).get("event").getAsString());
    }

    @Test
    void oneThatDoesNotCloseEndsTheJava() throws Exception {
        var a = open("a");
        var b = open("b");
        next(a);
        next(b);
        ask(b, "deaf");
        b.destroy();
        assertFalse(b.waitFor(500, TimeUnit.MILLISECONDS));
        assertTrue(a.isAlive());
        b.destroyForcibly();
        assertTrue(b.waitFor(5, TimeUnit.SECONDS));
        assertTrue(a.waitFor(5, TimeUnit.SECONDS), "started again by its own supervisor");
    }

    @Test
    void aNumberOpenedAgainEndsTheOneBefore() throws Exception {
        var before = open("a");
        next(before);
        var after = open("a");
        assertTrue(before.waitFor(5, TimeUnit.SECONDS));
        assertEquals("ready", next(after).get("event").getAsString());
        ask(after, "status");
        assertTrue(next(after).get("ok").getAsBoolean());
        assertTrue(after.isAlive());
    }
}
