package chatsgate.whatsappfx.daemon.transcribe;

/** PARTIAL: still being spoken, the text changes. FINAL: the live engine's last word on it. ENHANCED: replaced by the second, more accurate pass. */
public enum LineState {
    PARTIAL, FINAL, ENHANCED
}
