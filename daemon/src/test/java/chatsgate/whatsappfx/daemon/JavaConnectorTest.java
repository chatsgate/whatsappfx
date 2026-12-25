package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.CobaltConnector;
import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.ConnectorConfig;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** Which connector a number gets follows from who holds its session; and what was kept aside meanwhile is taken in once. */
class JavaConnectorTest {

    @Test
    void theConnectorThatHoldsTheSessionIsTheOneStarted() throws Exception {
        var id = "held" + System.nanoTime();
        var c = ConnectorConfig.of(id, new Config());
        assertFalse(CobaltConnector.has(id));
        assertEquals(c.exe().toString(), c.command().getFirst());

        var marker = Path.of(Paths2.sessionDb(id) + ".cobalt", "account-id.txt");
        Files.createDirectories(marker.getParent());
        Files.writeString(marker, UUID.randomUUID().toString());
        var args = Paths2.home().resolve("bin").resolve("cobalt").resolve("args");
        Files.deleteIfExists(args);
        assertThrows(IllegalStateException.class, c::command, "never the Go connector on a session it does not hold");

        Files.createDirectories(args.getParent());
        Files.writeString(args, "-version");
        var command = c.command();
        assertEquals(List.of("java", "@" + args, "--store", Paths2.sessionDb(id).toString()), command.subList(0, 4));
        assertTrue(command.contains("--connect=true"));

        Files.delete(marker);
        assertEquals(c.exe().toString(), c.command().getFirst(), "back with Go");
    }

    @Test
    void eventsKeptAsideAreTakenInOnceInTheirOrder() throws Exception {
        var id = "aside" + System.nanoTime();
        var folder = Files.createDirectories(Paths2.account(id));
        var file = folder.resolve("events-to-take-in.jsonl");
        Files.write(file, List.of("{\"event\":\"connected\",\"data\":{}}", "{\"event\":\"message\",\"data\":{\"id\":\"1\"}}", "{broken", "", "{\"event\":\"contact\",\"data\":{\"id\":\"2\"}}"));
        var got = new ArrayList<JsonObject>();
        TakeIn.once(id, got::add);
        assertEquals(List.of("message", "contact"), got.stream().map(e -> Json.str(e, "event")).toList());
        assertFalse(Files.exists(file));
        TakeIn.once(id, got::add);
        assertEquals(2, got.size());
    }
}
