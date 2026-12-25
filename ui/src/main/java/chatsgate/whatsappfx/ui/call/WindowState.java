package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;

/** The indicator and the key row for the state the call window is in; nothing here touches a node. */
final class WindowState {

    private WindowState() {}

    static Indicator indicator(CallPhase phase, TranscriptFeed feed, boolean on, boolean hasLines) {
        if (feed == null) return Indicator.NONE;
        if (phase == CallPhase.ENDED) return feed.saved() != null ? Indicator.SAVED : hasLines ? Indicator.SAVING : Indicator.NONE;
        if (!on) return Indicator.OFF;
        return switch (phase) {
            case CALLING, RINGING -> Indicator.WAITING;
            case CONNECTING -> Indicator.STARTING;
            default -> switch (feed.engine()) {
                case CLOUD -> feed.enhancing() ? Indicator.CLOUD : Indicator.DEEPGRAM;
                case GROQ_ALONE -> Indicator.GROQ;
                case LOCAL -> Indicator.LOCAL;
                case STOPPED -> Indicator.STOPPED;
            };
        };
    }

    /** The keys the bottom row shows, in order. */
    static String[] keys(LayoutMode mode, CallPhase phase, boolean on, boolean editing, boolean allowEdit, boolean hasFeed) {
        var ringing = phase == CallPhase.CALLING || phase == CallPhase.RINGING;
        if (phase == CallPhase.ENDED) return editing ? new String[]{"Up/Down", "Enter", "U", "F6", "Esc"} : new String[]{"F6", "F3", "End", "F1"};
        if (editing) return new String[]{"Up/Down", "Enter", "U", "F7", "Esc"};
        if (mode == LayoutMode.CLASSIC) return hasFeed ? new String[]{"F2", "F4", "F6", "F12", "F5", "Esc"} : new String[]{"F2", "F4", "F12", "F5", "Esc"};
        if (mode == LayoutMode.NARROW) return new String[]{"F2", "F4", "F6", "F1"};
        if (ringing) return new String[]{"F2", "F4", "F6", "F12", "F5", "Esc"};
        if (!on) return new String[]{"F6", "F2", "F4", "F12", "F5", "Esc"};
        return allowEdit ? new String[]{"F2", "F4", "F6", "F7", "F3", "F8", "F12", "F5", "End", "Esc"}
                : new String[]{"F2", "F4", "F6", "F3", "F8", "F12", "F5", "End", "Esc"};
    }

    /** Every key, for the explanation behind the indicator. */
    static String all(boolean allowEdit) {
        return "F2 Mute  ·  F4 Hang up  ·  F6 Transcript on or off  ·  " + (allowEdit ? "F7 Edit  ·  " : "")
                + "F3 Find  ·  F8 Copy  ·  F12 Microphone and speaker  ·  F5 Chat  ·  End Latest  ·  PgUp/PgDn Scroll  ·  F1 This  ·  Esc Minimise";
    }
}
