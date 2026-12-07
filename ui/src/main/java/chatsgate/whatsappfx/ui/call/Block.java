package chatsgate.whatsappfx.ui.call;

/** One piece of the transcript stream, in the order spoken: a line, a bracket of lines spoken at once, an interjection chip, a note. */
sealed interface Block permits One, Bracket, Chip, Note {

    /** Where it sits on the call clock, for ordering notes among lines. */
    double at();
}
