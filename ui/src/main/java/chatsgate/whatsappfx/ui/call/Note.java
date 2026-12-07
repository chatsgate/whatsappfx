package chatsgate.whatsappfx.ui.call;

/** A line of the window's own between the spoken ones: muted, transcription off or on again, a switch of engine. */
record Note(String id, double at, String text, boolean warn) implements Block {}
