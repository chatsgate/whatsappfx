package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.client.WhatsAppClientDisconnectReason;
import com.github.auties00.cobalt.client.linked.*;
import com.github.auties00.cobalt.exception.linked.WhatsAppSessionException;
import com.github.auties00.cobalt.listener.linked.*;
import com.github.auties00.cobalt.stanza.model.Stanza;
import com.github.auties00.cobalt.store.linked.*;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** One number: its store, its client, and what the app is told about its state (session.go, events.go). */
final class Session {
    /** Last word on a client before it is built; the tests point it at their own server with this. */
    static UnaryOperator<LinkedWhatsAppClientBuilder.Options.Web> prepare = options -> options;
    private static final long ACK_S = 5;

    final LinkedWhatsAppStoreFactory stores;
    final Path idFile;
    final ConcurrentMap<String, CompletableFuture<Long>> sentAt = new ConcurrentHashMap<>();
    private final Map<String, String> names = new ConcurrentHashMap<>();
    volatile LinkedWhatsAppClient client;
    private volatile boolean paired;
    private volatile String lastJid = "", logoutReason = "";
    private volatile long logoutAt;

    Session(Path folder, byte[] key) throws IOException {
        Files.createDirectories(folder);
        stores = key == null ? LinkedWhatsAppStoreFactory.persistent(folder) : LinkedWhatsAppStoreFactory.persistent(folder, key);
        idFile = folder.resolve("account-id.txt");
        if (Files.exists(idFile)) {
            var options = LinkedWhatsAppClient.builder().webClient(stores).loadConnection(UUID.fromString(Files.readString(idFile).strip()))
                    .orElseThrow(() -> new IOException("the session named in " + idFile + " is not there"));
            client = listen(ready((LinkedWhatsAppClientBuilder.Options.Web) options).registered().orElseThrow(() -> new IOException("the session is not linked")));
            paired = true;
        }
    }

    private LinkedWhatsAppClientBuilder.Options.Web ready(LinkedWhatsAppClientBuilder.Options.Web options) {
        options.plain();
        options.errorHandler((_, error) -> {
            Out.log("problem: " + error);
            return error.toErrorResult();
        });
        return prepare.apply(options);
    }

    LinkedWhatsAppStore store() { return client.store(); }

    boolean loggedIn() { return client != null && paired; }

    LinkedWhatsAppClient linked() {
        if (!loggedIn()) throw new IllegalStateException("not paired: run pair first");
        return client;
    }

    JsonObject status() {
        var now = client;
        var status = Out.of("loggedIn", loggedIn(), "connected", now != null && now.isConnected(), "needsPairing", !loggedIn(), "deviceDeleted", false);
        if (loggedIn()) {
            var account = store().accountStore();
            account.jid().ifPresent(jid -> {
                status.addProperty("jid", jid.toString());
                status.addProperty("user", jid.user());
            });
            account.lid().ifPresent(lid -> status.addProperty("lid", lid.toString()));
            status.addProperty("pushName", account.name().orElse(""));
        } else if (!lastJid.isEmpty()) {
            status.addProperty("lastJid", lastJid);
        }
        if (!logoutReason.isEmpty()) {
            status.addProperty("logoutReason", logoutReason);
            status.addProperty("logoutAt", logoutAt);
        }
        return status;
    }

    void state(String event, Object... extra) {
        var state = status();
        Out.of(extra).entrySet().forEach(each -> state.add(each.getKey(), each.getValue()));
        Out.event(event, state);
    }

    void connect() {
        if (client == null) throw new IllegalStateException("not paired: run pair first");
        if (!client.isConnected()) client.connect();
    }

    void disconnect() {
        if (client != null && client.isConnected()) client.disconnect();
    }

    void pairByCode() throws IOException {
        if (loggedIn()) throw new IllegalStateException("already paired as " + status().get("jid").getAsString() + " — run 'whatsappcli logout' first");
        disconnect();
        var options = ready(LinkedWhatsAppClient.builder().webClient(stores).createConnection());
        client = listen(options.unregistered(new LinkedWhatsAppClientVerificationHandler.Web.QrCode() {
            @Override
            public void handle(String code) { Out.event("qr", Out.of("code", code, "timeoutMs", 20000)); }

            @Override
            public LinkedWhatsAppClientPasskeyAuthenticator passkeyAuthenticator() { return null; }
        }));
        client.connect();
    }

    private LinkedWhatsAppClient listen(LinkedWhatsAppClient made) {
        made.addLoggedInListener(_ -> online(made));
        made.addDisconnectedListener((_, reason) -> offline(made, reason));
        var settings = new Settings(this);
        made.addNodeReceivedListener((_, stanza) -> stanza(settings, stanza));
        made.store().addListener((LinkedSettingListener) settings::changed);
        made.store().addListener((LinkedMessageStoreListener) (stanza, _, plaintext) -> {
            var message = Messages.received(made.store(), stanza, plaintext);
            name(message);
            Out.event("message", message);
        });
        return made;
    }

    private synchronized void online(LinkedWhatsAppClient made) {
        var account = made.store().accountStore();
        if (!paired) {
            paired = true;
            logoutReason = "";
            try {
                Files.writeString(idFile, account.uuid().toString());
            } catch (IOException error) {
                Out.log("the session's id could not be kept: " + error);
            }
            state("pair", "status", "success", "platform", account.primaryPlatform().map(platform -> platform.wireValue()).orElse(""));
        }
        lastJid = account.jid().map(Jid::toString).orElse(lastJid);
        Out.event("connected", status());
    }

    private synchronized void offline(LinkedWhatsAppClient made, WhatsAppClientDisconnectReason reason) {
        if (made != client || !paired) return;
        if (reason != WhatsAppClientDisconnectReason.LOGGED_OUT) {
            state("disconnected", "connected", false);
            return;
        }
        paired = false;
        logoutReason = "logged out";
        logoutAt = System.currentTimeMillis() / 1000;
        try {
            Files.deleteIfExists(idFile);
        } catch (IOException error) {
            Out.log("the old id could not be removed: " + error);
        }
        state("loggedout", "reason", logoutReason, "loggedIn", false, "connected", false, "needsPairing", true);
    }

    /** The name a person gives themselves comes with each message and is told when it is new. */
    private void name(JsonObject message) {
        var name = Messages.text(message, "pushName");
        var who = Jid.of(Messages.text(message, "sender")).toUserJid().toString();
        if (name.isEmpty() || name.equals(names.put(who, name))) return;
        // Cobalt does not keep the name; whatsmeow keeps it under both addresses of the person
        for (var each : new String[]{who, Messages.text(message, "senderAlt")}) {
            if (each.isEmpty()) continue;
            var jid = Jid.of(each).toUserJid();
            var contacts = store().contactStore();
            contacts.findContactByJid(jid).orElseGet(() -> contacts.addNewContact(jid)).setChosenName(name);
        }
        if (!message.get("fromMe").getAsBoolean()) Out.event("contact", Out.of("jid", who, "pushName", name));
    }

    private void stanza(Settings settings, Stanza stanza) {
        if (stanza.hasDescription("receipt")) settings.readElsewhere(stanza);
        if (stanza.hasDescription("ack") && "message".equals(stanza.getAttributeAsString("class", ""))) {
            sentAt.computeIfAbsent(stanza.getAttributeAsString("id", ""), _ -> new CompletableFuture<>()).complete(stanza.getAttributeAsLong("t", 0L));
        } else if (stanza.hasDescription("ib")) {
            stanza.streamChildren("offline").forEach(offline -> Out.event("offlinesync", Out.of("count", offline.getAttributeAsLong("count", 0L))));
        }
    }

    /** The server's time of a message we sent, from its acknowledgement. */
    long sentAt(String id) {
        try {
            return sentAt.computeIfAbsent(id, _ -> new CompletableFuture<>()).get(ACK_S, TimeUnit.SECONDS);
        } catch (InterruptedException | ExecutionException | TimeoutException late) {
            return System.currentTimeMillis() / 1000;
        } finally {
            sentAt.remove(id);
        }
    }
}
