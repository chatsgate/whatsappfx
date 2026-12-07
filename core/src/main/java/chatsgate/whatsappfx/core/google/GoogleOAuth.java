package chatsgate.whatsappfx.core.google;

import chatsgate.whatsappfx.core.Log;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Google's installed-app OAuth flow with the person's own client ({@code credentials.json}, type "Desktop app"): PKCE (S256), a
 * loopback redirect to 127.0.0.1 on a free port, the system browser. Plain {@code java.net.http}. Tokens are never logged.
 */
public final class GoogleOAuth {

    public static final String SCOPE_CONTACTS = "https://www.googleapis.com/auth/contacts.readonly";
    public static final String SCOPE_OTHER = "https://www.googleapis.com/auth/contacts.other.readonly";
    /** Only to label the account by its address (non-sensitive scope). */
    public static final String SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email";

    /** The parts of credentials.json that matter. */
    public record Client(String clientId, String clientSecret, String authUri, String tokenUri) { }

    /** What a finished authorisation gives. */
    public record Tokens(String refreshToken, String accessToken, long expiresAtMillis) { }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Gson GSON = new Gson();
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    private GoogleOAuth() { }

    /** Reads a credentials.json of a "Desktop app" client (or, tolerated, a "web" one). */
    public static Client readClient(Path file) throws IOException {
        return parseClient(Files.readString(file));
    }

    public static Client parseClient(String json) {
        var root = GSON.fromJson(json, JsonObject.class);
        var o = root == null ? null : root.has("installed") ? root.getAsJsonObject("installed") : root.has("web") ? root.getAsJsonObject("web") : null;
        if (o == null || !o.has("client_id")) throw new IllegalArgumentException("this is not a Google OAuth client file: it has no \"installed\" client_id (create a Desktop app client)");
        var secret = o.has("client_secret") ? o.get("client_secret").getAsString() : "";
        return new Client(o.get("client_id").getAsString(), secret,
                o.has("auth_uri") ? o.get("auth_uri").getAsString() : "https://accounts.google.com/o/oauth2/v2/auth",
                o.has("token_uri") ? o.get("token_uri").getAsString() : "https://oauth2.googleapis.com/token");
    }

    static String verifier() {
        var b = new byte[48];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String challenge(String verifier) {
        try {
            var d = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(d);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The address the person is sent to. */
    static String authUrl(Client c, String scopes, int port, String state, String challenge) {
        var q = new LinkedHashMap<String, String>();
        q.put("client_id", c.clientId());
        q.put("redirect_uri", "http://127.0.0.1:" + port);
        q.put("response_type", "code");
        q.put("scope", scopes);
        q.put("state", state);
        q.put("code_challenge", challenge);
        q.put("code_challenge_method", "S256");
        q.put("access_type", "offline");
        q.put("prompt", "consent");
        return c.authUri() + "?" + form(q);
    }

    /**
     * Opens the browser and waits (up to {@code waitMinutes}) for Google to send the person back. Blocks: never on the FX thread.
     * {@code opener} receives the URL (the app opens the system browser; a test can catch it).
     */
    public static Tokens authorize(Client c, String scopes, int waitMinutes, java.util.function.Consumer<String> opener) throws Exception {
        var verifier = verifier();
        var state = verifier().substring(0, 24);
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(waitMinutes * 60 * 1000);
            opener.accept(authUrl(c, scopes, server.getLocalPort(), state, challenge(verifier)));
            String code = null, error = null;
            while (code == null && error == null) {
                try (var s = server.accept()) {
                    s.setSoTimeout(10_000);
                    var in = new java.io.BufferedReader(new java.io.InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
                    String line;
                    try { line = in.readLine(); } catch (java.net.SocketTimeoutException idle) { line = null; } // a browser's speculative connection
                    String body;
                    if (line == null || !line.startsWith("GET ")) { body = "Nothing here."; }
                    else {
                        var q = query(line.split(" ")[1]);
                        if (!state.equals(q.get("state"))) { body = "This page is not the one WhatsappFx is waiting for."; }
                        else if (q.containsKey("error")) { error = q.get("error"); body = "Google refused: " + error + ". You can close this tab."; }
                        else if (q.containsKey("code")) { code = q.get("code"); body = "Connected. You can close this tab and go back to WhatsappFx."; }
                        else body = "Nothing here.";
                    }
                    var bytes = ("<!doctype html><meta charset=utf-8><title>WhatsappFx</title><body style=\"font:18px sans-serif;margin:3em\">" + body.replace("<", "&lt;")).getBytes(StandardCharsets.UTF_8);
                    s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    s.getOutputStream().write(bytes);
                }
            }
            if (error != null) throw new IllegalStateException("Google refused the sign-in: " + error);
            var p = new LinkedHashMap<String, String>();
            p.put("client_id", c.clientId());
            if (!c.clientSecret().isBlank()) p.put("client_secret", c.clientSecret());
            p.put("code", code);
            p.put("code_verifier", verifier);
            p.put("grant_type", "authorization_code");
            p.put("redirect_uri", "http://127.0.0.1:" + server.getLocalPort());
            var t = post(c.tokenUri(), p);
            if (!t.has("refresh_token")) throw new IllegalStateException("Google gave no refresh token; remove WhatsappFx under your Google account's third-party access and add the account again");
            return new Tokens(t.get("refresh_token").getAsString(), t.get("access_token").getAsString(), expiry(t));
        }
    }

    /** A fresh access token from a refresh token. */
    public static Tokens refresh(Client c, String refreshToken) throws Exception {
        var p = new LinkedHashMap<String, String>();
        p.put("client_id", c.clientId());
        if (!c.clientSecret().isBlank()) p.put("client_secret", c.clientSecret());
        p.put("refresh_token", refreshToken);
        p.put("grant_type", "refresh_token");
        var t = post(c.tokenUri(), p);
        return new Tokens(refreshToken, t.get("access_token").getAsString(), expiry(t));
    }

    private static long expiry(JsonObject t) {
        var secs = t.has("expires_in") ? t.get("expires_in").getAsLong() : 3600;
        return System.currentTimeMillis() + (secs - 60) * 1000;
    }

    private static JsonObject post(String uri, Map<String, String> p) throws Exception {
        var req = HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(p))).build();
        var res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        var o = GSON.fromJson(res.body(), JsonObject.class);
        if (res.statusCode() != 200 || o == null || !o.has("access_token")) {
            // the body names the error and never holds a token when the call failed
            var why = o != null && o.has("error") ? o.get("error").getAsString() + (o.has("error_description") ? ": " + o.get("error_description").getAsString() : "") : "HTTP " + res.statusCode();
            throw new TokenException(why);
        }
        return o;
    }

    /** The token endpoint said no; {@code invalidGrant} means the refresh token no longer works and the account must be added again. */
    public static final class TokenException extends IOException {
        public TokenException(String m) { super(m); }
        public boolean invalidGrant() { return getMessage() != null && getMessage().startsWith("invalid_grant"); }
    }

    static Map<String, String> query(String target) {
        var out = new LinkedHashMap<String, String>();
        var i = target.indexOf('?');
        if (i < 0) return out;
        for (var kv : target.substring(i + 1).split("&")) {
            var e = kv.indexOf('=');
            if (e < 0) continue;
            out.put(java.net.URLDecoder.decode(kv.substring(0, e), StandardCharsets.UTF_8), java.net.URLDecoder.decode(kv.substring(e + 1), StandardCharsets.UTF_8));
        }
        return out;
    }

    static String form(Map<String, String> p) {
        var b = new StringBuilder();
        for (var e : p.entrySet()) {
            if (b.length() > 0) b.append('&');
            b.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=').append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return b.toString();
    }

    /** Opens a page in the person's own browser. */
    public static void openBrowser(String url) {
        try {
            var os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else if (os.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
        } catch (IOException e) {
            Log.warn("could not open the browser: " + e.getMessage());
        }
    }
}
