package chatsgate.whatsappfx.ui.theme;

import module java.base;

/**
 * The looked-up colour names the stylesheets use (chat, settings, cards, call), each bound to a role of {@link Roles}. A window's
 * root carries all of them as its style, so a change of theme or of the number's colour is one new style string.
 */
final class Css {

    static final String[][] NAMES = {
            {"-wa-app", "app"}, {"-wa-rail", "rail"}, {"-wa-side", "side"}, {"-wa-header-top", "head"}, {"-wa-header-bottom", "headB"},
            {"-wa-chat-top", "chat"}, {"-wa-chat-bottom", "chatB"}, {"-wa-in-top", "inT"}, {"-wa-in-bottom", "inB"}, {"-wa-text", "text"},
            {"-wa-muted", "muted"}, {"-wa-time-in", "timeIn"}, {"-wa-line", "line"}, {"-wa-hover", "hover"}, {"-wa-select", "sel"},
            {"-wa-input", "input"}, {"-wa-search", "search"}, {"-wa-chip", "chip"}, {"-wa-day", "day"}, {"-wa-day-text", "dayText"},
            {"-wa-status", "status"}, {"-wa-fkey", "fkey"}, {"-wa-fkey-text", "fkeyText"}, {"-wa-card-top", "card"}, {"-wa-card-bottom", "cardB"},
            {"-wa-card-title", "cardTitle"}, {"-wa-card-text", "cardText"}, {"-wa-card-dim", "cardDim"}, {"-c-bg-top", "callBg"}, {"-c-bg-bottom", "callBgB"},
            {"-c-btn-top", "callBtn"}, {"-c-btn-bottom", "callBtnB"}, {"-tray-card", "trayCard"}, {"-tray-border", "trayBorder"}, {"-tray-text", "trayText"},
            {"-tray-dim", "trayDim"}, {"-wa-hi", "hi"}, {"-wa-hi-out", "hiOut"}, {"-wa-lo", "lo"}, {"-wa-card-shadow", "cardShadow"}, {"-wa-inner", "inner"},
            {"-wa-accent", "acc"}, {"-wa-accent-top", "accTop"}, {"-wa-on-accent", "onAcc"}, {"-wa-accent-ink", "accInk"}, {"-wa-out-top", "outT"},
            {"-wa-out-bottom", "outB"}, {"-wa-text-out", "outText"}, {"-wa-time-out", "timeOut"}, {"-wa-tick-read", "tick"}, {"-wa-chip-on", "chipOn"},
            {"-wa-chip-on-text", "chipOnText"}, {"-wa-card-label", "cardLabel"}, {"-c-them", "them"}, {"-c-me", "me"}, {"-tray-band-top", "trayBandT"},
            {"-tray-band-bottom", "trayBandB"},
            {"-wa-frame", "wash"}, {"-wa-frame-hover", "washHover"}, {"-wa-frame-select", "washSel"}, {"-wa-frame-chip", "washChip"},
            {"-wa-frame-fkey", "washFkey"}, {"-wa-frame-search", "washSearch"}, {"-wa-frame-muted", "washMuted"}, {"-wa-frame-icon", "washIcon"},
            {"-wa-card-edge", "cardEdgeLine"}, {"-wa-card-drop", "cardDrop"}, {"-wa-pop", "pop"}, {"-wa-pop-select", "popSel"}, {"-wa-pop-line", "popLine"},
            {"-wa-warn", "warn"}, {"-wa-warn-text", "warnText"}, {"-wa-danger", "danger"}, {"-wa-danger-text", "dangerText"}, {"-wa-link", "link"},
            {"-wa-scroll", "scroll"}, {"-wa-strike", "strike"}, {"-wa-switch-off", "switchOff"}, {"-wa-knob", "knob"}, {"-wa-card-stack", "cardStack"},
            {"-wa-cc", "ccBg"}, {"-wa-cc-text", "ccText"}, {"-wa-reply", "replyBg"}, {"-wa-ok", "okBg"}, {"-wa-ok-text", "okText"}, {"-wa-no", "noBg"},
            {"-wa-no-text", "noText"}, {"-wa-loc", "locBg"}, {"-wa-loc-text", "locText"}, {"-wa-disc", "disc"}, {"-wa-figure", "figure"},
            {"-c-in", "callIn"}, {"-c-out", "callOut"}, {"-c-chat", "callChat"}, {"-c-head", "callHead"}, {"-c-text", "callText"}, {"-c-dim", "callDim"},
            {"-c-line", "callLine"}, {"-c-btn-ink", "callBtnInk"}, {"-c-avatar", "callAvatar"}, {"-c-key", "keyBg"}, {"-c-key-text", "keyText"},
            {"-c-amber", "cAmber"}, {"-c-teal", "cTeal"}, {"-c-you", "cYou"}, {"-c-panel", "cPanel"}, {"-c-panel-2", "cPanel2"}, {"-c-panel-line", "cPanelLine"},
            {"-c-ink-2", "cInk2"}, {"-c-ink-3", "cInk3"}, {"-c-info", "cInfo"}, {"-c-info-ink", "cInfoInk"}, {"-c-mark", "cMark"}, {"-c-changed", "cChanged"},
            {"-tray-sel", "traySel"}, {"-tray-line", "trayLine"}, {"-tray-band-text", "trayBandText"},
            {"-wa-wall", "wall"}, {"-wa-doodle", "doodle"}, {"-wa-bub-in", "bubIn"}, {"-wa-bub-out", "bubOut"}, {"-wa-bub-ink", "bubInk"},
            {"-wa-bub-out-ink", "bubOutInk"}, {"-wa-bub-time", "bubTime"}, {"-wa-bub-out-time", "bubOutTime"}, {"-wa-bub-shade", "bubShade"},
            {"-wa-quote-in", "quoteIn"}, {"-wa-quote-out", "quoteOut"}, {"-wa-react-chip", "reactChip"}, {"-wa-react-line", "reactLine"},
            {"-wa-day-chip", "dayChip"}, {"-wa-day-chip-text", "dayChipText"}, {"-wa-missed", "missed"}, {"-wa-call-ico", "callIco"},
            {"-wa-tick-blue", "tickRead"}, {"-wa-deleted-ink", "deletedInk"}, {"-wa-scrim", "scrim"}};

    private Css() {}

    /** All the names, for a root's style. */
    static String style(Map<String, String> roles) {
        var sb = new StringBuilder();
        for (var n : NAMES) {
            var v = roles.get(n[1]);
            if (v != null) sb.append(n[0]).append(": ").append(v).append("; ");
        }
        return sb.toString();
    }
}
