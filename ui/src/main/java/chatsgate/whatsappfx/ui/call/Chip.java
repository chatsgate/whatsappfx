package chatsgate.whatsappfx.ui.call;

/** A very short interjection ("yes", "mm") said inside the other person's line: a small chip after it, no bracket. */
record Chip(CallLine line) implements Block {

    @Override public double at() { return line.start(); }
}
