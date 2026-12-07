package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallSession;

/** The line under the name: what the call is doing, or how long it has lasted. For an ended call, pass the time it ended. */
final class CallStatus {

    private CallStatus() {}

    static String of(CallSession s, long nowMs) {
        return switch (s.phase()) {
            case CALLING -> "Calling…";
            case RINGING -> "Ringing…";
            case CONNECTING -> "Connecting…" + devices(s);
            case ACTIVE -> clock(nowMs - s.activeSince()) + (s.muted() ? "  ·  muted" : "") + devices(s);
            case ENDED -> "Call ended" + (s.activeSince() > 0 ? "  ·  " + clock(nowMs - s.activeSince()) : "") + why(s.endReason());
        };
    }

    static String devices(CallSession s) {
        return (s.noMicrophone() ? "  ·  no microphone" : "") + (s.noSpeaker() ? "  ·  no speaker" : "") + (s.otherDevice() == null ? "" : "\n" + s.otherDevice())
                + (s.echoHint() == null ? "" : "\n" + s.echoHint());
    }

    /** The reason, on its own line, when it tells the person something they did not just do themselves. */
    static String why(String reason) {
        return reason == null || reason.isBlank() || switch (reason) { case "hung up here", "hangup", "ended" -> true; default -> false; }
                ? "" : "\n" + reason.replace('_', ' ');
    }

    /** 0:07, 12:34, 1:02:03. */
    static String clock(long ms) {
        var t = Math.max(0, ms / 1000);
        var h = t / 3600;
        var m = t / 60 % 60;
        var sec = t % 60;
        return h > 0 ? "%d:%02d:%02d".formatted(h, m, sec) : "%d:%02d".formatted(m, sec);
    }
}
