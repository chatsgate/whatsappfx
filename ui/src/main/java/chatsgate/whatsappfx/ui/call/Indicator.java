package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
/**
 * The privacy indicator: whether this call is being written down, and by whom. {@code full} is the header pill's text (with the
 * contact for WAITING), {@code brief} the narrow window's; {@code style} the pill's colour; {@code live} pulses its dot and puts
 * "Transcribing" in the title bar.
 */
enum Indicator {
    WAITING("Transcribes when %s answers", "Not yet", "pill-off", false, false),
    STARTING("Starting transcription…", "Starting…", "pill-start", true, false),
    CLOUD("Transcribing · Deepgram + Groq", "Transcribing", "pill-rec", true, true),
    DEEPGRAM("Transcribing · Deepgram", "Transcribing", "pill-rec", true, true),
    GROQ("Transcribing · Groq", "Transcribing", "pill-rec", true, true),
    LOCAL("Transcribing · on this " + chatsgate.whatsappfx.wire.Os.DEVICE, "On this " + chatsgate.whatsappfx.wire.Os.DEVICE, "pill-loc", true, true),
    STOPPED("Transcription stopped", "Stopped", "pill-off", false, false),
    OFF("Not transcribing · F6", "Off · F6", "pill-off", false, false),
    SAVING("Saving the transcript…", "Saving…", "pill-start", true, false),
    SAVED("Transcript saved", "Saved", "pill-saved", false, false),
    NONE("", "", "pill-off", false, false);

    final String full, brief, style;
    final boolean dot, live;

    Indicator(String full, String brief, String style, boolean dot, boolean live) {
        this.full = full;
        this.brief = brief;
        this.style = style;
        this.dot = dot;
        this.live = live;
    }

    String text(String contact, boolean narrow) {
        var t = narrow ? brief : full.formatted(contact);
        return Keys.shown() ? t : t.replace(" · F6", "");
    }
}
