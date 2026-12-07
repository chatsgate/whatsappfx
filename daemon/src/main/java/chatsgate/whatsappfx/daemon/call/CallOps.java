package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

/**
 * The call verbs of whatsappcli (call.place, call.accept, call.hangup, call.mute). The approval is checked before these run, as for
 * any other write (see Verbs); a call answered or placed this way opens the call window like one started in the app, so the person
 * at the PC always sees that the microphone is in use and can hang up.
 */
public final class CallOps {

    private CallOps() {}

    /** {@code ownOnly} (tests): refused unless the chat called is another number linked in this app. */
    public static Map<String, Object> place(Hub hub, String chat, boolean ownOnly) throws Exception {
        var e = CallEngines.of(hub);
        if (!e.canPlace()) throw new IllegalStateException(why(hub));
        if (ownOnly && !OwnNumbers.of(hub.accounts).test(chat))
            throw new IllegalStateException("not placed: " + chat + " is not one of the numbers linked in this app (--own-only)");
        return summary(e.place(chat, false));
    }

    /**
     * {@code ownOnly} (tests): refused, before anything is sent, unless that call id rings here from another number linked in this app,
     * by the connector's own record of who is calling (never the chat the command named).
     */
    public static Map<String, Object> answer(Hub hub, String chat, String id, boolean ownOnly) throws Exception {
        var e = CallEngines.of(hub);
        if (!e.canAnswer()) throw new IllegalStateException(why(hub));
        if (ownOnly) {
            var peer = e instanceof ConnectorCallEngine c ? c.ringingPeer(callId(id)) : null;
            if (!OwnNumbers.of(hub.accounts).test(peer))
                throw new IllegalStateException("not answered: call " + callId(id) + (peer == null ? " is not ringing here" : " is not from one of the numbers linked in this app") + " (--own-only)");
        }
        return summary(e.answer(chat, callId(id), false));
    }

    public static Map<String, Object> hangup(Hub hub, String id) {
        var s = live(hub, id);
        s.hangup();
        return summary(s);
    }

    public static Map<String, Object> mute(Hub hub, String id, boolean on) {
        var s = live(hub, id);
        s.mute(on);
        return summary(s);
    }

    /** What the CLI is told about a call; never the audio socket's token. */
    static Map<String, Object> summary(CallSession s) {
        var m = new LinkedHashMap<String, Object>();
        m.put("ok", true);
        m.put("callId", s.callId());
        m.put("chat", s.chat());
        m.put("phase", s.phase().name().toLowerCase(Locale.ROOT));
        m.put("muted", s.muted());
        if (s.endReason() != null) m.put("endReason", s.endReason());
        return m;
    }

    static CallSession live(Hub hub, String id) {
        var s = "live".equals(hub.config.callsMode()) ? ConnectorCallEngine.of(hub).find(callId(id)) : null;
        if (s == null) throw new IllegalArgumentException("no call " + callId(id) + " is going on from this PC");
        return s;
    }

    /** The bare call id, or the row id of the calls list ({@code call-<callId>-<state>}). */
    static String callId(String id) {
        if (!id.startsWith("call-")) return id;
        var rest = id.substring(5);
        var dash = rest.lastIndexOf('-');
        return dash > 0 ? rest.substring(0, dash) : rest;
    }

    /** Why calls cannot be answered or placed now, in words the person can act on. */
    public static String why(Hub hub) {
        if (!"live".equals(hub.config.callsMode()))
            return "calls are taken on the phone: set calls = \"live\" in whatsappfx_settings.toml (or WHATSAPPFX_CALLS=live) and restart WhatsappFx";
        var state = hub.callsState();
        return state == null ? "the connector has not said it carries calls yet (is it connected?)" : "the connector cannot carry calls: " + state;
    }

    /** The name to show for a chat: the contact or chat name, else its number. */
    public static String nameOf(Hub hub, String chat) {
        var info = hub.chat(chat);
        if (info.name() != null && !info.name().isBlank()) return info.name();
        var user = chat == null ? "" : chat.split("[:@]")[0];
        return chat != null && chat.endsWith("@s.whatsapp.net") ? "+" + user : user;
    }
}
