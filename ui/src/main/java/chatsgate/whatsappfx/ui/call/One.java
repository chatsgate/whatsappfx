package chatsgate.whatsappfx.ui.call;

/** A line on its own. */
record One(CallLine line) implements Block {

    @Override public double at() { return line.start(); }
}
