package chatsgate.whatsappfx.daemon.timeline;

import module java.base;

/**
 * Listing rows (as {@code messages} prints them) turned into what a person sees: the rows that only react, edit or delete are
 * gone, their target carries the result; the rows of one call are one row. Pure: the ops and calls come from {@link Timeline}.
 */
public final class Merge {

    static final List<String> MEDIA = List.of("mediaKind", "mimetype", "filename", "size", "mediaState", "localPath", "localSha256");

    private Merge() {}

    public static List<Map<String, Object>> rows(List<Map<String, Object>> rows, Set<String> opIds, Map<String, Effect> effects,
                                                 Map<String, CallSummary> calls, boolean group) {
        var out = new ArrayList<Map<String, Object>>(rows.size());
        var callsShown = new HashSet<String>();
        for (var r : rows) {
            var id = str(r.get("id"));
            if (id != null && opIds.contains(id)) continue;
            var call = CallRows.callId(id);
            if (call != null && calls.containsKey(call)) {
                if (callsShown.add(call)) out.add(call(r, calls.get(call)));
                continue;
            }
            out.add(apply(r, effects.get(id), group));
        }
        return out;
    }

    /** One message with what later messages did to it. */
    static Map<String, Object> apply(Map<String, Object> row, Effect e, boolean group) {
        var m = new LinkedHashMap<>(row);
        var mine = Boolean.TRUE.equals(row.get("fromMe"));
        var reactions = new ArrayList<Map<String, Object>>();
        if (e != null) {
            if (e.text() != null && e.editFromMe() == mine && (mine || sameActor(e.editActor(), row))) {
                m.put("text", e.text());
                m.put("edited", true);
            }
            if (e.deleted() && (e.revokeFromMe() == mine && (mine || sameActor(e.revokeActor(), row)) || group)) {
                m.put("deleted", true);
                m.put("deletedBy", e.revokeFromMe() ? "me" : e.revokeFromMe() == mine && sameActor(e.revokeActor(), row) ? "sender" : "admin");
                m.put("text", null);
                m.remove("edited");
                for (var k : MEDIA) if (m.containsKey(k)) m.put(k, null);
                return m;
            }
            for (var x : e.reactions().values())
                reactions.add(reaction(x.emoji(), x.actor(), x.fromMe()));
        }
        var own = str(row.get("reaction"));
        if (own != null && !own.isBlank() && reactions.stream().noneMatch(x -> Boolean.TRUE.equals(x.get("fromMe"))))
            reactions.add(reaction(own, "me", true));
        if (!reactions.isEmpty()) m.put("reactions", reactions);
        return m;
    }

    static Map<String, Object> reaction(String emoji, String actor, boolean fromMe) {
        var x = new LinkedHashMap<String, Object>();
        x.put("emoji", emoji);
        x.put("from", actor);
        x.put("fromMe", fromMe);
        return x;
    }

    /** The row of a call: its first moment, its words, and the summary under "call". */
    static Map<String, Object> call(Map<String, Object> row, CallSummary s) {
        var m = new LinkedHashMap<>(row);
        m.put("id", "call-" + s.callId());
        m.put("ts", s.ts());
        m.put("fromMe", s.outgoing());
        var detail = s.detail();
        m.put("text", s.title() + (detail.isEmpty() ? "" : " · " + detail));
        for (var k : MEDIA) if (m.containsKey(k)) m.put(k, null);
        var c = new LinkedHashMap<String, Object>();
        c.put("callId", s.callId());
        c.put("media", s.video() ? "video" : "voice");
        c.put("direction", s.outgoing() ? "out" : "in");
        c.put("outcome", s.outcome());
        if (s.elsewhere()) c.put("elsewhere", true);
        if (s.seconds() != null) c.put("seconds", s.seconds());
        if (s.audio() != null) c.put("audio", s.audio());
        if (s.transcript() != null) c.put("transcript", s.transcript());
        m.put("call", c);
        return m;
    }

    /**
     * The same person, by the number part of their jid (sender or phone number). False only when an address of the same kind
     * names someone else: a LID cannot be compared with a phone number here, which is no reason to refuse.
     */
    static boolean sameActor(String actor, Map<String, Object> row) {
        var a = digits(actor);
        if (a == null) return true;
        var jids = Stream.of(str(row.get("sender")), str(row.get("senderPn"))).filter(j -> digits(j) != null).toList();
        if (jids.stream().anyMatch(j -> a.equals(digits(j)))) return true;
        return jids.stream().noneMatch(j -> server(j).equals(server(actor)));
    }

    static String server(String jid) {
        var at = jid.indexOf('@');
        return at < 0 ? "" : jid.substring(at + 1);
    }

    static String digits(String jid) {
        if (jid == null || jid.isBlank() || jid.equals("me")) return null;
        var at = jid.indexOf('@');
        var local = at < 0 ? jid : jid.substring(0, at);
        var colon = local.indexOf(':');
        return colon < 0 ? local : local.substring(0, colon);
    }

    static String str(Object v) { return v == null ? null : String.valueOf(v); }
}
