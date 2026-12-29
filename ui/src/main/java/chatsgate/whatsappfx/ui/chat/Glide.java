package chatsgate.whatsappfx.ui.chat;

import javafx.animation.AnimationTimer;

/** A notch of the wheel spread over a quarter of a second: every frame goes a share of what is left, so a list glides instead of jumping three rows (PRP 002S). */
final class Glide extends AnimationTimer {

    /** Nanoseconds in which what is left falls to 37 percent, and the longest a late frame may count. */
    static final double FALL = 55e6, LATE = 100e6;

    final RowList<?> view;
    /** After every step: who follows the place of the list. */
    Runnable moved = () -> { };
    double left;
    private long last;

    Glide(RowList<?> view) { this.view = view; }

    void push(double down) {
        if (left * down < 0) left = 0;
        if (left == 0) { last = 0; start(); }
        left += down;
    }

    void end() {
        if (left == 0) return;
        left = 0;
        stop();
    }

    @Override
    public void handle(long now) {
        if (left == 0 || view.standsAt(left > 0)) { end(); return; }
        var share = 1 - Math.exp(-(last == 0 ? 16.7e6 : Math.min(now - last, LATE)) / FALL);
        last = now;
        var by = Math.copySign(Math.min(Math.abs(left), Math.max(1, Math.abs(left) * share)), left);
        view.pixels(by);
        if (Math.abs(left - by) < 0.01) end();
        else left -= by;
        moved.run();
    }
}
