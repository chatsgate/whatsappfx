package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** What was kept aside while a number moved between connectors is taken in once. */
class TakeInTest {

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
