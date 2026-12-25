package chatsgate.whatsappfx.daemon.timeline;

import module java.base;

/**
 * The call rows of a chat folded into one {@link CallSummary} per call. The connector journals a row per state with id
 * {@code call-<callId>-<state>} and text like "audio call offer" or "call terminate (timeout)"; the recording of a call taken on
 * this PC is {@code call-<callId>-recorded}, an audio attachment. Read from the index fields alone (msgId, fromMe, ts, text,
 * mediaState, localPath), no journal line needed.
 */
public final class CallRows {

    /** A call still ringing after this long with no end recorded has ended without word of it. */
    static final long RING_LIMIT_S = 90;

    private CallRows() {}

    /** {@code id} of a call row: "call-<callId>-<state>" (null when it is not one). */
    public static String callId(String id) {
        if (id == null || !id.startsWith("call-")) return null;
        var end = id.lastIndexOf('-');
        return end <= 5 ? null : id.substring(5, end);
    }

    static String state(String id) {
        return id.substring(id.lastIndexOf('-') + 1);
    }

    /** {@code rows}: maps with msgId (or id), fromMe, ts, text, mediaState, localPath; {@code now} in seconds. */
    public static Map<String, CallSummary> of(List<Map<String, Object>> rows, long now) {
        var byCall = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (var r : rows) {
            var id = id(r);
            var call = callId(id);
            if (call != null) byCall.computeIfAbsent(call, k -> new ArrayList<>()).add(r);
        }
        var out = new LinkedHashMap<String, CallSummary>();
        byCall.forEach((call, states) -> out.put(call, summary(call, states, now)));
        return out;
    }

    static CallSummary summary(String call, List<Map<String, Object>> rows, long now) {
        rows.sort(Comparator.comparingLong(r -> num(r.get("ts"))));
        var s = new CallSummary().callId(call).ts(num(rows.getFirst().get("ts"))).endTs(num(rows.getLast().get("ts")));
        Map<String, Object> accept = null, terminate = null, recorded = null, reject = null, offer = null;
        Boolean outgoing = null;
        for (var r : rows) {
            var state = state(id(r));
            var text = str(r.get("text"));
            if (text != null && text.startsWith("video")) s.video(true);
            if (!Set.of("recorded", "audiodeleted", "declined").contains(state) && outgoing == null) outgoing = Boolean.TRUE.equals(r.get("fromMe"));
            switch (state) {
                case "offer" -> offer = offer == null ? r : offer;
                case "accept" -> accept = accept == null ? r : accept;
                case "terminate" -> terminate = terminate == null ? r : terminate;
                case "reject", "declined" -> reject = reject == null ? r : reject; // declined: here, by our own clock, which may be before the offer's
                case "recorded" -> recorded = r;
                default -> { }
            }
        }
        s.outgoing(outgoing != null ? outgoing : true);
        if (accept != null) s.elsewhere(String.valueOf(str(accept.get("text"))).contains("(elsewhere)"));
        if (recorded != null) recordedHere(s, recorded);
        if (accept != null || recorded != null) {
            s.outcome("answered");
            if (s.seconds() == null && accept != null && terminate != null)
                s.seconds(Math.max(0, num(terminate.get("ts")) - num(accept.get("ts"))));
        } else if (reject != null || reason(terminate).contains("reject")) s.outcome("declined");
        else if (terminate == null && now - s.ts() < RING_LIMIT_S) s.outcome("ringing");
        else s.outcome(s.outgoing() ? "no-answer" : "missed");
        return s;
    }

    /** The length the recording knows ("call recorded on this PC, m:ss"), and its file while it is there. */
    static void recordedHere(CallSummary s, Map<String, Object> r) {
        s.recorded(true);
        var text = String.valueOf(str(r.get("text")));
        var m = java.util.regex.Pattern.compile("(\\d+):(\\d\\d)\\s*$").matcher(text);
        if (m.find()) s.seconds(Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2)));
        var path = str(r.get("localPath"));
        if (path != null && "done".equals(str(r.get("mediaState"))) && Files.isRegularFile(Path.of(path))) {
            s.audio(path);
            var md = sibling(Path.of(path), ".md");
            if (Files.isRegularFile(md)) s.transcript(md.toString());
        }
    }

    static Path sibling(Path p, String ext) {
        var name = p.getFileName().toString();
        var dot = name.lastIndexOf('.');
        return p.resolveSibling((dot < 0 ? name : name.substring(0, dot)) + ext);
    }

    static String reason(Map<String, Object> r) {
        var t = r == null ? null : str(r.get("text"));
        if (t == null) return "";
        var open = t.indexOf('(');
        return open < 0 ? "" : t.substring(open).toLowerCase(Locale.ROOT);
    }

    static String id(Map<String, Object> r) {
        var v = r.get("msgId");
        return str(v != null ? v : r.get("id"));
    }

    static String str(Object v) { return v == null ? null : String.valueOf(v); }

    static long num(Object v) { return v instanceof Number n ? n.longValue() : 0; }
}
