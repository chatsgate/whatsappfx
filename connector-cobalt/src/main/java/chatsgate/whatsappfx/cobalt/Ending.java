package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.Stanza;

import java.util.Map;

/** Why the server ended a connection, in its own words: a refused login ("failure") or an error on a running one. */
record Ending(boolean onConnect, int code, String conflict, int ban, long expires, String message) {
    static final int LOGGED_OUT = 401, BANNED = 402, OUTDATED = 405;
    private static final Map<Integer, String> REASONS = Map.of(LOGGED_OUT, "logged out from another device", BANNED, "account temporarily banned", 403, "primary device was logged out",
            406, "logged out for unknown reason", OUTDATED, "client is out of date", 409, "client user agent was rejected", 413, "messenger crypto auth token has expired",
            414, "messenger crypto auth token is invalid");
    private static final Map<Integer, String> BANS = Map.of(101, "you sent too many messages to people who don't have you in their address books", 102, "too many people blocked you",
            103, "you created too many groups with people who don't have you in their address books", 104, "you sent the same message to too many people",
            106, "you sent too many messages to a broadcast list");

    static Ending of(Stanza stanza) {
        var refused = stanza.hasDescription("failure");
        return new Ending(refused, stanza.getAttributeAsInt(refused ? "reason" : "code", 0), stanza.getChild("conflict").map(each -> each.getAttributeAsString("type", "")).orElse(""),
                stanza.getAttributeAsInt("code", 0), stanza.getAttributeAsLong("expire", 0L), stanza.getAttributeAsString("message", ""));
    }

    String reason() { return code + ": " + REASONS.getOrDefault(code, "unknown error"); }

    /** The words of whatsmeow, which the app shows. */
    String banReason() { return ban + ": " + BANS.getOrDefault(ban, "you may have violated the terms of service (unknown error)"); }
}
