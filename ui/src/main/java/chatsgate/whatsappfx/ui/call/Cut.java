package chatsgate.whatsappfx.ui.call;

/** A tick inside a line where the other person started speaking, at {@code at} on the call clock; {@code label} may be null. */
record Cut(double at, String label) {}
