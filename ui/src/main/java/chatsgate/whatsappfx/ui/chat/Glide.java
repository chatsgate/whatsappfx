package chatsgate.whatsappfx.ui.chat;

import javafx.animation.AnimationTimer;

/**
 * The wheel and the touch pad: a list picks up speed towards its new place and slows down before it, as if a spring without a bounce drew it there
 * (PRP 002S). Every step goes in, the smallest too: Windows lets a touch pad run out in ever smaller ones, and that is what is seen as slowing down.
 */
final class Glide extends AnimationTimer {

    /** How hard the spring draws, per second: 90 percent of the way in 0.13 s. The longest a late frame may count, in seconds. */
    static final double PULL = 30, LATE = 0.1;

    final RowList<?> view;
    /** After every step: who follows the place of the list. */
    Runnable moved = () -> { };
    double left;
    private double speed;
    private long last;
    private boolean on;

    Glide(RowList<?> view) { this.view = view; }

    void push(double down) {
        if (left * down < 0) left = 0;
        left += down;
        if (on) return;
        on = true;
        last = 0;
        start();
    }

    void end() {
        left = speed = 0;
        if (!on) return;
        on = false;
        stop();
    }

    @Override
    public void handle(long now) {
        if (!on || view.standsAt(left > 0)) { end(); return; }
        var t = last == 0 ? 1 / 60.0 : Math.min((now - last) / 1e9, LATE);
        last = now;
        var by = step(t);
        view.pixels(by);
        if (Math.abs(left) < 0.5 && Math.abs(speed) < 20) end();
        moved.run();
    }

    /** What the spring moves in {@code t} seconds. */
    double step(double t) {
        var fade = Math.exp(-PULL * t);
        var c = speed - PULL * left;
        var after = (left - c * t) * fade;
        speed = (speed - PULL * c * t) * fade;
        var by = left - after;
        left = after;
        return by;
    }
}
