package chatsgate.whatsappfx.daemon.timeline;

import datapotter.datahelper.Data;

/**
 * One call as one row of the chat, folded from the rows the connector journals per state (offer, accept, reject, terminate) and the
 * recording filed on this PC. {@code outcome}: answered, missed, declined, no-answer or ringing; {@code elsewhere}: picked up on
 * another device; {@code seconds} null when unknown; {@code audio} and {@code transcript} the files of a call recorded here, when
 * they are still there.
 */
@Data
public final class CallSummary extends CallSummary_A {

    String callId;
    boolean video;
    boolean outgoing;
    String outcome;
    boolean elsewhere;
    Long seconds;
    long ts;
    long endTs;
    boolean recorded;
    String audio;
    String transcript;

    /** As WhatsApp words it: "Missed voice call", "Video call" ... */
    public String title() {
        var what = video ? "video call" : "voice call";
        return switch (outcome == null ? "" : outcome) {
            case "missed" -> "Missed " + what;
            case "declined" -> outgoing ? cap(what) : "Declined " + what;
            case "ringing" -> outgoing ? "Calling…" : "Incoming " + what;
            default -> cap(what);
        };
    }

    /** The line under the title: how long, or why there was no call. */
    public String detail() {
        var len = seconds == null ? null : length(seconds);
        return switch (outcome == null ? "" : outcome) {
            case "answered" -> elsewhere ? "Answered on another device" + (len == null ? "" : " · " + len) : len == null ? "Answered" : len;
            case "declined" -> outgoing ? "Declined" : "";
            case "no-answer" -> "No answer";
            default -> "";
        };
    }

    public static String length(long s) {
        if (s < 60) return s + " sec";
        if (s < 3600) return s / 60 + ":" + String.format("%02d", s % 60) + " min";
        return s / 3600 + ":" + String.format("%02d:%02d", s % 3600 / 60, s % 60) + " h";
    }

    static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }
}
