package chatsgate.whatsappfx.core.google;

import chatsgate.whatsappfx.wire.PatientMove;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The names in the person's Google address books, kept on this machine so a chat can be called what the phone calls it.
 *
 * <p>Layout under {@code <home>/google/}: {@code credentials.json} (the person's own OAuth client, copied here), {@code accounts.json}
 * (one entry per Google account: address, the refresh token SEALED by {@link Secrets}, last sync), and one {@code contacts-<n>.json}
 * per account (the cached entries and the sync tokens). All user-only where the system allows. Nothing here is a secret except the
 * sealed refresh token, and nothing is ever logged but counts.
 *
 * <p>Matching is by phone number: every cached entry's numbers are reduced to international digits ({@link Phones}) and indexed
 * to the name; WhatsApp's side is the digits of a jid. The first account in the list wins when two have the same number, and a saved
 * contact wins over an "other contact" (people only emailed).
 */
public final class GoogleContacts {

    public static final long REFRESH_EVERY_MILLIS = Duration.ofHours(6).toMillis();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String API = "https://people.googleapis.com/v1/";

    /** One linked Google account as stored; the token is sealed. */
    public static final class Account {
        public String id;
        public String email;
        public String sealedRefreshToken;
        public boolean includeOther;
        public long addedAt;
        public long lastSyncAt;
        /** "ok", or what went wrong in a sentence for the settings window. */
        public String lastStatus;
        public int contacts;
        public int numbers;
    }

    /** What is cached for one account. */
    static final class Cache {
        String connectionsToken;
        String otherToken;
        Map<String, PeopleParser.Entry> connections = new LinkedHashMap<>();
        Map<String, PeopleParser.Entry> other = new LinkedHashMap<>();
    }

    private static volatile GoogleContacts shared;

    private final Path dir;
    private final List<Account> accounts = new ArrayList<>();
    private final Map<String, Cache> caches = new ConcurrentHashMap<>();
    private final Map<String, String[]> accessTokens = new ConcurrentHashMap<>(); // account id -> {token, expiresAt}
    private volatile Map<String, String> index = Map.of();
    private volatile String defaultCountry = "";
    private volatile boolean started;
    private volatile boolean countryKnown;

    public GoogleContacts(Path dir) {
        this.dir = dir;
        load();
    }

    /** The one instance for this app's home. */
    public static GoogleContacts shared() {
        var s = shared;
        if (s == null) synchronized (GoogleContacts.class) {
            if (shared == null) shared = new GoogleContacts(Paths2.home().resolve("google"));
            s = shared;
        }
        return s;
    }

    // ---------------------------------------------------------------------------------------------------------------- lookup

    /** The address-book name for a number's digits (or a jid), or null. Never blocks, never touches the network. */
    public String nameFor(String digitsOrJid) {
        var d = Phones.ofJid(digitsOrJid);
        return d == null ? null : index.get(d);
    }

    public boolean hasAccounts() {
        synchronized (accounts) { return !accounts.isEmpty(); }
    }

    /** The calling code (no plus) for numbers written the national way. */
    public void defaultCountry(String cc) {
        var v = cc == null ? "" : Phones.digitsOf(cc);
        var first = !countryKnown;
        countryKnown = true;
        if (!v.equals(defaultCountry)) {
            var changed = !first;
            defaultCountry = v;
            // numbers were read with the old code: list in full again at the next sync
            if (changed) for (var a : accounts()) { var c = cache(a.id); c.connectionsToken = null; c.otherToken = null; }
            rebuildIndex();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------- credentials

    public Path credentialsFile() { return dir.resolve("credentials.json"); }

    public boolean hasCredentials() { return Files.isRegularFile(credentialsFile()); }

    /** Checks the file, then keeps a copy under the home. The original may be deleted afterwards. */
    public void setCredentials(Path chosen) throws IOException {
        GoogleOAuth.readClient(chosen); // throws a sentence when it is not a Google client file
        Files.createDirectories(dir);
        writePrivate(credentialsFile(), Files.readString(chosen));
    }

    public String clientId() {
        try { return GoogleOAuth.readClient(credentialsFile()).clientId(); } catch (Exception e) { return null; }
    }

    // ---------------------------------------------------------------------------------------------------------------- accounts

    public List<Account> accounts() {
        synchronized (accounts) { return List.copyOf(accounts); }
    }

    /**
     * The sign-in in the system browser, then a first sync. Blocks for as long as the person takes (up to five minutes): never on the
     * FX thread.
     */
    public Account addAccount(boolean includeOther, java.util.function.Consumer<String> opener) throws Exception {
        if (!hasCredentials()) throw new IllegalStateException("choose your credentials.json first");
        var client = GoogleOAuth.readClient(credentialsFile());
        var scopes = GoogleOAuth.SCOPE_CONTACTS + " " + GoogleOAuth.SCOPE_EMAIL + (includeOther ? " " + GoogleOAuth.SCOPE_OTHER : "");
        var t = GoogleOAuth.authorize(client, scopes, 5, opener);
        var a = new Account();
        a.email = email(t.accessToken());
        a.id = Long.toString(Math.abs((a.email == null ? t.refreshToken() : a.email.toLowerCase()).hashCode()), 36);
        a.includeOther = includeOther;
        a.addedAt = System.currentTimeMillis();
        a.sealedRefreshToken = Secrets.seal(t.refreshToken());
        a.lastStatus = "added, not synced yet";
        synchronized (accounts) {
            accounts.removeIf(x -> x.id.equals(a.id));
            accounts.add(a);
        }
        accessTokens.put(a.id, new String[]{t.accessToken(), Long.toString(t.expiresAtMillis())});
        caches.remove(a.id);
        saveAccounts();
        sync(a.id);
        return a;
    }

    public void removeAccount(String id) {
        synchronized (accounts) { accounts.removeIf(x -> x.id.equals(id)); }
        caches.remove(id);
        accessTokens.remove(id);
        try { Files.deleteIfExists(cacheFile(id)); } catch (IOException e) { Log.warn("google cache not deleted: " + e.getMessage()); }
        saveAccounts();
        rebuildIndex();
    }

    // ---------------------------------------------------------------------------------------------------------------- sync

    /** Syncs every account; returns a line for the settings window. Blocks. */
    public String syncAll() {
        var ids = accounts().stream().map(a -> a.id).toList();
        var parts = new ArrayList<String>();
        for (var id : ids) {
            try { sync(id); } catch (Exception e) { Log.warn("google sync failed: " + e.getMessage()); }
            var a = find(id);
            if (a != null) parts.add(a.email + ": " + a.lastStatus);
        }
        return parts.isEmpty() ? "No Google account." : String.join("; ", parts);
    }

    /** One account, incrementally by sync token. A token Google no longer honours (HTTP 410) means a full list again. */
    public synchronized void sync(String id) throws Exception {
        var a = find(id);
        if (a == null) return;
        try {
            var client = GoogleOAuth.readClient(credentialsFile());
            var token = accessToken(client, a);
            var cache = cache(id);
            cache.connectionsToken = pull(token, "people/me/connections", "personFields=names,nicknames,organizations,phoneNumbers&pageSize=1000",
                    "connections", cache.connectionsToken, cache.connections);
            if (a.includeOther) cache.otherToken = pull(token, "otherContacts", "readMask=names,phoneNumbers&pageSize=1000",
                    "otherContacts", cache.otherToken, cache.other);
            else { cache.other.clear(); cache.otherToken = null; }
            a.lastSyncAt = System.currentTimeMillis();
            a.lastStatus = "ok";
            a.contacts = cache.connections.size() + cache.other.size();
            a.numbers = (int) java.util.stream.Stream.concat(cache.connections.values().stream(), cache.other.values().stream()).mapToInt(e -> e.phones().size()).sum();
            saveCache(id, cache);
        } catch (GoogleOAuth.TokenException e) {
            a.lastStatus = e.invalidGrant() ? "Google ended the access: add this account again" : "sign-in failed: " + e.getMessage();
            throw e;
        } catch (Exception e) {
            a.lastStatus = "sync failed: " + e.getMessage();
            throw e;
        } finally {
            saveAccounts();
            rebuildIndex();
        }
    }

    /** Pages through a list endpoint into {@code into}; returns the sync token for next time. */
    private String pull(String access, String path, String params, String field, String syncToken, Map<String, PeopleParser.Entry> into) throws Exception {
        var token = syncToken;
        for (var attempt = 0; attempt < 2; attempt++) {
            var full = token == null;
            if (full) into.clear();
            String next = null, newToken = null;
            var expired = false;
            do {
                var url = API + path + "?" + params + "&requestSyncToken=true"
                        + (full ? "" : "&syncToken=" + enc(token)) + (next == null ? "" : "&pageToken=" + enc(next));
                var res = GoogleOAuth.HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                        .header("Authorization", "Bearer " + access).GET().build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 410 && !full) { expired = true; break; } // the sync token expired: list in full again
                if (res.statusCode() != 200) throw new IOException("Google People API answered HTTP " + res.statusCode() + errorText(res.body()));
                var o = GSON.fromJson(res.body(), JsonObject.class);
                if (o.has(field)) for (var p : o.getAsJsonArray(field)) {
                    var e = PeopleParser.parse(p.getAsJsonObject(), defaultCountry);
                    if (e == null) {
                        // an entry that lost its name or its numbers is no longer a match
                        if (p.getAsJsonObject().has("resourceName")) into.remove(p.getAsJsonObject().get("resourceName").getAsString());
                    } else if (e.deleted()) into.remove(e.resource());
                    else into.put(e.resource(), e);
                }
                next = o.has("nextPageToken") ? o.get("nextPageToken").getAsString() : null;
                if (o.has("nextSyncToken")) newToken = o.get("nextSyncToken").getAsString();
            } while (next != null);
            if (expired) { token = null; continue; }
            return newToken;
        }
        throw new IOException("Google kept refusing the sync token");
    }

    private static String errorText(String body) {
        try {
            var o = GSON.fromJson(body, JsonObject.class);
            var m = o.getAsJsonObject("error").get("message").getAsString();
            return ": " + m;
        } catch (Exception e) {
            return "";
        }
    }

    private String accessToken(GoogleOAuth.Client client, Account a) throws Exception {
        var have = accessTokens.get(a.id);
        if (have != null && Long.parseLong(have[1]) > System.currentTimeMillis()) return have[0];
        var t = GoogleOAuth.refresh(client, Secrets.open(a.sealedRefreshToken));
        accessTokens.put(a.id, new String[]{t.accessToken(), Long.toString(t.expiresAtMillis())});
        return t.accessToken();
    }

    private String email(String access) {
        try {
            var res = GoogleOAuth.HTTP.send(HttpRequest.newBuilder(URI.create("https://www.googleapis.com/oauth2/v3/userinfo"))
                    .header("Authorization", "Bearer " + access).GET().build(), HttpResponse.BodyHandlers.ofString());
            var o = GSON.fromJson(res.body(), JsonObject.class);
            return o != null && o.has("email") ? o.get("email").getAsString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** A background thread: a first sync a little after start, then every six hours. Once. */
    public synchronized void startBackground() {
        if (started) return;
        started = true;
        Thread.ofVirtual().name("wa-google-sync").start(() -> {
            try {
                Thread.sleep(Duration.ofSeconds(20));
                while (true) {
                    if (hasAccounts() && hasCredentials()) {
                        var due = accounts().stream().anyMatch(a -> System.currentTimeMillis() - a.lastSyncAt > REFRESH_EVERY_MILLIS);
                        if (due) Log.info("google contacts: " + syncAll());
                    }
                    Thread.sleep(Duration.ofMinutes(30));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------- index

    private void rebuildIndex() {
        var m = new LinkedHashMap<String, String>();
        // saved contacts of every account first (accounts in the order added), then the people only emailed
        for (var pass = 0; pass < 2; pass++)
            for (var a : accounts()) {
                var c = cache(a.id);
                for (var e : (pass == 0 ? c.connections : c.other).values())
                    for (var p : e.phones()) m.putIfAbsent(p, e.name());
            }
        index = m;
    }

    /** For tests: replaces everything with these entries (number digits to name) under one account. */
    void putForTest(String accountId, boolean other, PeopleParser.Entry... entries) {
        synchronized (accounts) {
            if (accounts.stream().noneMatch(a -> a.id.equals(accountId))) {
                var a = new Account();
                a.id = accountId;
                a.email = accountId;
                accounts.add(a);
            }
        }
        var c = cache(accountId);
        for (var e : entries) (other ? c.other : c.connections).put(e.resource(), e);
        rebuildIndex();
    }

    // ---------------------------------------------------------------------------------------------------------------- files

    private Account find(String id) {
        synchronized (accounts) { return accounts.stream().filter(a -> a.id.equals(id)).findFirst().orElse(null); }
    }

    private Path cacheFile(String id) { return dir.resolve("contacts-" + id + ".json"); }

    private Cache cache(String id) {
        return caches.computeIfAbsent(id, k -> {
            try {
                if (Files.isRegularFile(cacheFile(k))) {
                    var c = GSON.fromJson(Files.readString(cacheFile(k)), Cache.class);
                    if (c != null) {
                        if (c.connections == null) c.connections = new LinkedHashMap<>();
                        if (c.other == null) c.other = new LinkedHashMap<>();
                        return c;
                    }
                }
            } catch (Exception e) {
                Log.warn("google cache unreadable, starting again: " + e.getMessage());
            }
            return new Cache();
        });
    }

    private void saveCache(String id, Cache c) throws IOException {
        Files.createDirectories(dir);
        writePrivate(cacheFile(id), GSON.toJson(c));
    }

    private void load() {
        var f = dir.resolve("accounts.json");
        try {
            if (Files.isRegularFile(f)) {
                var list = GSON.fromJson(Files.readString(f), Account[].class);
                if (list != null) accounts.addAll(List.of(list));
            }
        } catch (Exception e) {
            Log.warn("google accounts unreadable: " + e.getMessage());
        }
        rebuildIndex();
    }

    private void saveAccounts() {
        try {
            Files.createDirectories(dir);
            writePrivate(dir.resolve("accounts.json"), GSON.toJson(accounts()));
        } catch (IOException e) {
            Log.warn("google accounts not saved: " + e.getMessage());
        }
    }

    private static void writePrivate(Path f, String text) throws IOException {
        var tmp = f.resolveSibling(f.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        try {
            Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows: the home is under the user's own profile
        }
        PatientMove.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
