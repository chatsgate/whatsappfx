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
    static final Set<Session> started = ConcurrentHashMap.newKeySet(); // those open now; for tests, as prepare
    private static final long ACK_S = 5;

    /** What a new device tells the phone about itself while linking; it cannot be changed later without linking again. */
    record Wishes(String name, boolean allHistory, int days, int quotaMb) {}

    private final Wishes wishes;
    final Out out;
    final Path spool;
    final Media media;
    private final Traffic traffic;
    final Calls calls = new Calls(this);
    final boolean callsLive;

    final LinkedWhatsAppStoreFactory stores;
    final Path idFile;
    final ConcurrentMap<String, CompletableFuture<Long>> sentAt = new ConcurrentHashMap<>();
    private final Map<String, String> names = new ConcurrentHashMap<>();
    volatile LinkedWhatsAppClient client;
    private static final long CODE_S = 40, RETRY_MS = Long.getLong("wfx.retry", 60_000), RESET_MS = 1000;
    private static final long[] DIAL_MS = {1000, 3000};

    private volatile boolean paired, up, stayOffline, leaving;
    private volatile String lastJid = "", logoutReason = "", banReason = "";
    private volatile long logoutAt, banUntil;
    private volatile Ending ending;
    private volatile CompletableFuture<String> code;

    private final Path goStore; // where the connector in Go kept the login, up to 0.3.16

    Session(Out out, Path store, Path spool, byte[] key, Wishes wishes, boolean callsLive) throws IOException {
        this.out = out;
        this.traffic = new Traffic(out);
        this.wishes = wishes;
        this.callsLive = callsLive;
        this.spool = spool;
        this.goStore = store;
        var folder = folder(store.toString());
        this.media = new Media(this, spool);
        Files.createDirectories(folder);
        stores = key == null ? LinkedWhatsAppStoreFactory.persistent(folder) : LinkedWhatsAppStoreFactory.persistent(folder, key);
        idFile = idFile(folder);
        if (Files.exists(idFile)) {
            var options = LinkedWhatsAppClient.builder().webClient(stores).loadConnection(UUID.fromString(Files.readString(idFile).strip()))
                    .orElseThrow(() -> new IOException("the session named in " + idFile + " is not there"));
            client = listen(ready((LinkedWhatsAppClientBuilder.Options.Web) options).registered().orElseThrow(() -> new IOException("the session is not linked")));
            paired = true;
            lastJid = store().accountStore().jid().map(Jid::toString).orElse("");
        }
    }

    /** The Go connector's store is a file; Cobalt's is a folder beside it, which names the session in use. */
    static Path folder(String store) { return Path.of(store + ".cobalt"); }

    static Path idFile(Path folder) { return folder.resolve("account-id.txt"); }

    private LinkedWhatsAppClientBuilder.Options.Web ready(LinkedWhatsAppClientBuilder.Options.Web options) {
        options.plain();
        options.device(LinkedWhatsAppClientDevice.web()); // the browser the Go connector says it is; Cobalt's own choice is the Windows app
        options.errorHandler((_, error) -> {
            out.note("problem: " + error);
            var waits = code;
            if (waits != null) waits.completeExceptionally(error);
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
        if (callsLive) status.addProperty("calls", "live");
        if (!logoutReason.isEmpty()) {
            status.addProperty("logoutReason", logoutReason);
            status.addProperty("logoutAt", logoutAt);
        }
        if (!banReason.isEmpty()) {
            status.addProperty("banReason", banReason);
            status.addProperty("banUntil", banUntil);
        }
        return status;
    }

    void state(String event, Object... extra) {
        var state = status();
        Out.of(extra).entrySet().forEach(each -> state.add(each.getKey(), each.getValue()));
        out.event(event, state);
    }

    void connect() {
        stayOffline = false;
        dial();
    }

    private void dial() {
        var made = client;
        if (made == null) throw new IllegalStateException("not paired: run pair first");
        for (var i = 0; !made.isConnected(); i++) {
            ending = null;
            made.connect(); // a failed dial is only told to the error handler
            if (made.isConnected() || ending != null) return;
            if (i == DIAL_MS.length) throw new IllegalStateException("could not connect to WhatsApp");
            pause(DIAL_MS[i]);
        }
    }

    /** Cobalt replaces a connection it once had; a first one that fails (the computer just woke, no network yet) is tried again here. */
    void connectUntilUp() {
        while (!stayOffline && paired && !client.isConnected()) {
            try {
                dial();
                return;
            } catch (RuntimeException error) {
                out.note("connect failed, trying again in " + RETRY_MS / 1000 + " s: " + error.getMessage());
            }
            pause(RETRY_MS);
        }
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    void stayOffline() {
        stayOffline = true;
        up = false; // asked for, so nobody has to be told
        if (client != null && client.isConnected()) client.disconnect();
    }

    /** For good: offline, saved, its files free again, whatever the connection was doing. */
    void close() throws IOException {
        traffic.close();
        stayOffline();
        var made = client;
        if (made == null) return;
        made.disconnect(); // also one that is waiting to connect again
        made.store().close();
    }

    private LinkedWhatsAppClientBuilder.Options.Web unpaired() throws IOException {
        if (loggedIn()) throw new IllegalStateException("already paired as " + status().get("jid").getAsString() + " — run 'whatsappcli logout' first");
        var old = client;
        client = null;
        if (old != null) { // an attempt that led to nothing
            old.disconnect();
            old.store().delete();
        }
        return ready(LinkedWhatsAppClient.builder().webClient(stores).createConnection());
    }

    private void pair(LinkedWhatsAppClient made) {
        client = made;
        made.store().syncStore().setLinkedDeviceName(wishes.name()).setFullHistorySyncRequired(wishes.allHistory())
                .setHistoryFullSyncDays(wishes.days() > 0 ? wishes.days() : null).setHistoryStorageQuotaMb(wishes.quotaMb()).setHistoryThumbnailSyncDays(60);
        connect();
    }

    /** Links by a code that the person types into the phone. */
    JsonObject pairByNumber(String phone) throws Exception {
        if (phone.isEmpty()) throw new IllegalArgumentException("phone required, in full international form without + or spaces");
        var options = unpaired();
        var digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 6) throw new IllegalArgumentException("no code was given: phone number too short");
        if (digits.startsWith("0")) throw new IllegalArgumentException("no code was given: international phone number required (must not start with 0)");
        var waits = code = new CompletableFuture<>();
        try {
            pair(listen(options.unregistered(Long.parseLong(digits), new LinkedWhatsAppClientVerificationHandler.Web.PairingCode() {
                @Override
                public void handle(String value) { waits.complete(value.substring(0, 4) + "-" + value.substring(4)); }

                @Override
                public LinkedWhatsAppClientPasskeyAuthenticator passkeyAuthenticator() { return null; }
            })));
            var value = waits.get(CODE_S, TimeUnit.SECONDS);
            out.event("paircode", Out.of("code", value));
            return Out.of("code", value, "method", "code");
        } catch (ExecutionException refused) {
            throw new IllegalStateException("no code was given: " + refused.getCause().getMessage());
        } catch (TimeoutException silent) {
            throw new IllegalStateException("no code was given: no answer from WhatsApp");
        } finally {
            code = null;
        }
    }

    void pairByCode() throws IOException {
        pair(listen(unpaired().unregistered(new LinkedWhatsAppClientVerificationHandler.Web.QrCode() {
            @Override
            public void handle(String code) { out.event("qr", Out.of("code", code, "timeoutMs", 20000)); }

            @Override
            public LinkedWhatsAppClientPasskeyAuthenticator passkeyAuthenticator() { return null; }
        })));
    }

    private LinkedWhatsAppClient listen(LinkedWhatsAppClient made) {
        made.addLoggedInListener(_ -> online(made));
        made.addDisconnectedListener((_, reason) -> offline(made, reason));
        made.store().syncStore().setHistoryDiscarded(true); // the app keeps the messages, not Cobalt a second time
        made.store().addListener((LinkedHistoryListener) new History(this)::part);
        var settings = new Settings(this);
        made.addNodeReceivedListener((_, stanza) -> stanza(settings, stanza));
        made.addNodeSentListener((_, stanza) -> {
            traffic.sent(stanza);
            if (stanza.hasDescription("call")) shape(stanza, true);
        });
        made.store().addListener((LinkedSettingListener) settings::changed);
        calls.talks.listen(made);
        made.store().addListener((LinkedMessageStoreListener) (stanza, _, plaintext) -> {
            var message = Messages.received(made.store(), stanza, plaintext);
            name(message);
            out.event("message", message);
        });
        return made;
    }

    private synchronized void online(LinkedWhatsAppClient made) {
        if (made != client) return;
        var account = made.store().accountStore();
        up = true;
        if (!paired) {
            paired = true;
            logoutReason = banReason = "";
            try {
                FirstMove.keep(idFile, account.uuid().toString());
            } catch (IOException error) {
                out.note("the session's id could not be kept: " + error);
            }
            state("pair", "status", "success", "platform", account.primaryPlatform().map(platform -> platform.wireValue()).orElse(""));
        }
        lastJid = account.jid().map(Jid::toString).orElse(lastJid);
        out.event("connected", status());
    }

    private synchronized void offline(LinkedWhatsAppClient made, WhatsAppClientDisconnectReason reason) {
        if (made != client || leaving) return;
        var why = ending;
        var was = up;
        ending = null;
        up = false;
        if (why != null && why.onConnect() && why.code() == Ending.OUTDATED) {
            Thread.startVirtualThread(() -> outdated(made));
        } else if (!paired) {
            if (why != null && why.onConnect()) out.event("connectfailure", Out.of("reason", why.reason(), "message", why.message()));
        } else if (reason == WhatsAppClientDisconnectReason.LOGGED_OUT) {
            loggedOut(why == null ? new Ending(false, Ending.LOGGED_OUT, "", 0, 0, "") : why);
        } else if (why != null && why.onConnect() && why.code() == Ending.BANNED) {
            banReason = why.banReason();
            banUntil = System.currentTimeMillis() / 1000 + why.expires();
            state("banned", "code", banReason, "expiresInSec", why.expires());
        } else if (why != null && why.onConnect() && reason != WhatsAppClientDisconnectReason.RECONNECTING) {
            out.event("connectfailure", Out.of("reason", why.reason(), "message", why.message()));
        } else if (why != null && why.conflict().equals("replaced")) {
            state("disconnected", "reason", "stream-replaced");
        } else if (was) {
            state("disconnected", "connected", false);
        }
    }

    /** WhatsApp ended the link; Cobalt has deleted the session by now. Ready to be linked again without being asked. */
    private void loggedOut(Ending why) {
        var text = why.reason();
        var last = status(); // still with the number and the hidden id
        Out.of("reason", text, "code", why.code(), "onConnect", why.onConnect(), "loggedIn", false, "connected", false, "needsPairing", true).entrySet()
                .forEach(each -> last.add(each.getKey(), each.getValue()));
        paired = false;
        out.event("loggedout", last);
        Thread.startVirtualThread(() -> {
            logoutReason = text;
            logoutAt = System.currentTimeMillis() / 1000;
            pause(RESET_MS);
            rearm("logged out: " + text);
        });
    }

    private synchronized JsonObject rearm(String reason) {
        calls.talks.none("the link to WhatsApp was reset");
        client = null;
        paired = up = false;
        try {
            FirstMove.retire(goStore);
            Files.deleteIfExists(idFile);
        } catch (IOException error) {
            out.note("the old id could not be removed: " + error);
        }
        var told = Out.of("rearmed", true, "reason", reason, "previousJid", lastJid, "state", "ready to pair");
        state("session.reset", "rearmed", true, "reason", reason, "previousJid", lastJid, "state", "ready to pair");
        return told;
    }

    /** Ends the link from here, on the phone too unless only this side is asked for; a server that refuses does not keep the session alive. */
    JsonObject forget(boolean local) throws IOException {
        var made = client;
        var route = "local";
        if (made != null && paired) {
            leaving = true;
            try {
                if (!local) try {
                    made.logout();
                    route = "server";
                } catch (RuntimeException error) {
                    out.note("logout: the server refused (" + error.getMessage() + "); forgetting the device locally");
                }
                made.disconnect();
                made.store().delete();
            } finally {
                leaving = false;
            }
        }
        logoutReason = "forgotten here (" + route + ")";
        logoutAt = System.currentTimeMillis() / 1000;
        var told = made != null && paired ? rearm("forget requested")
                : Out.of("rearmed", false, "reason", "forget requested", "state", "already unpaired and ready to pair");
        told.addProperty("route", route);
        return told;
    }

    /** WhatsApp refuses the version number: only a newer one from its own page is taken, and only then. */
    private void outdated(LinkedWhatsAppClient made) {
        var account = made.store().accountStore();
        var old = account.clientVersion();
        try {
            var newest = Version.newest();
            if (newest.tertiary().orElse(0) <= old.tertiary().orElse(0)) throw new IllegalStateException("there is no newer one (its page says " + newest + ")");
            account.setClientVersion(newest);
            out.note("version " + old + " refused by WhatsApp: connecting again as " + newest);
        } catch (Exception error) {
            out.note("version " + old + " refused by WhatsApp, and " + error.getMessage());
            out.event("outdated", null);
            return;
        }
        if (stayOffline || made != client) return;
        if (paired) connectUntilUp();
        else made.connect();
    }

    /** The name a person gives themselves comes with each message and is told when it is new. */
    private void name(JsonObject message) {
        var name = Messages.text(message, "pushName");
        var who = Jid.of(Messages.text(message, "sender")).toUserJid().toString();
        if (name.isEmpty() || name.equals("-") || name.equals(names.put(who, name))) return;
        // Cobalt does not keep the name; whatsmeow keeps it under both addresses of the person
        for (var each : new String[]{who, Messages.text(message, "senderAlt")}) {
            if (each.isEmpty()) continue;
            var jid = Jid.of(each).toUserJid();
            var contacts = store().contactStore();
            contacts.findContactByJid(jid).orElseGet(() -> contacts.addNewContact(jid)).setChosenName(name);
        }
        out.event("contact", Out.of("jid", who, "pushName", name));
    }

    /** The log must never stand in the way of a call. */
    private void shape(Stanza stanza, boolean sent) {
        try {
            Shape.log(out, stanza, sent);
        } catch (RuntimeException error) {
            out.note("calls: a stanza that could not be described: " + error);
        }
    }

    private void stanza(Settings settings, Stanza stanza) {
        traffic.received(stanza);
        if (stanza.hasDescription("failure") || stanza.hasDescription("stream:error")) out.note("the server ended the connection: " + (ending = Ending.of(stanza))); // the conflict type tells a removed device from the rest
        if (stanza.hasDescription("call") || stanza.hasDescription("ack") && "call".equals(stanza.getAttributeAsString("class", ""))) shape(stanza, false);
        if (stanza.hasDescription("call")) calls.heard(stanza);
        if (stanza.hasDescription("receipt")) settings.readElsewhere(stanza);
        if (stanza.hasDescription("notification") && stanza.getAttributeAsString("type", "").equals("mediaretry")) media.answered(stanza);
        if (stanza.hasDescription("ack") && "message".equals(stanza.getAttributeAsString("class", ""))) {
            sentAt.computeIfAbsent(stanza.getAttributeAsString("id", ""), _ -> new CompletableFuture<>()).complete(stanza.getAttributeAsLong("t", 0L));
        } else if (stanza.hasDescription("ib")) {
            stanza.streamChildren("offline").forEach(offline -> out.event("offlinesync", Out.of("count", offline.getAttributeAsLong("count", 0L))));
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
