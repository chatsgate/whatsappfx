package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.*;
import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.scene.input.ScrollEvent;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;

/** What the eye gets of a turned wheel: a notch every 90 ms as a hand sends it, the frames that come and how far each one moves the list; at once and gliding (PRP 002S). Scratch home; {@code fill} first. */
public final class WheelFrames {

    static RowList<?> view;

    public static void main(String[] a) throws Exception {
        start();
        var hub = PreviewData.open().all().get(0);
        if (a.length > 0) { ScrollData.add(hub, 400, 900); System.out.println("filled"); System.exit(0); }
        fx(() -> { ChatWindow.show(hub, ScrollData.LONG); ChatWindow.current(hub).stage.setMaximized(true); return null; });
        var w = fx(() -> ChatWindow.current(hub));
        for (var i = 0; i < 200 && !fx(() -> w.pane.items.size() > 20 && w.list.rows.size() > 300); i++) Thread.sleep(50);
        view = w.pane.view;
        for (var round = 0; round < 3; round++) for (var glide : new boolean[]{false, true}) {
            fx(() -> { view.scrollTo(view.items.size() - 1); return null; });
            Thread.sleep(500);
            run((round == 0 ? "(warming up) " : "") + (glide ? "glide" : "at once"), glide);
        }
        System.exit(0);
    }

    static void run(String what, boolean glide) throws Exception {
        var gaps = new ArrayList<Double>();
        var steps = new ArrayList<Double>();
        var done = new CountDownLatch(1);
        var cpu = ScrollMem.OS.getProcessCpuTime();
        fx(() -> {
            new AnimationTimer() {
                long from, last, sent;
                double was = place();
                @Override public void handle(long now) {
                    if (from == 0) from = now;
                    var at = place();
                    if (last != 0) { gaps.add((now - last) / 1e6); steps.add(Math.abs(at - was)); }
                    last = now;
                    was = at;
                    if (now - from > 3.3e9) { stop(); done.countDown(); return; }
                    if (now - from < 3e9 && now - sent > 90e6) { sent = now; notch(glide); }
                }
            }.start();
            return null;
        });
        done.await(60, TimeUnit.SECONDS);
        var ms = (ScrollMem.OS.getProcessCpuTime() - cpu) / 1e6;
        var still = steps.stream().filter(s -> s < 0.5).count();
        gaps.sort(null);
        steps.sort(null);
        System.out.printf("WHEEL %-22s %3d frames in 3.3 s, gap median %.1f ms, 95%% %.1f, worst %.0f; %d of them without movement; a step median %.0f px, 95%% %.0f, largest %.0f; way %.0f px; processor %.0f ms%n", what, gaps.size(),
                at(gaps, 0.5), at(gaps, 0.95), gaps.getLast(), still, at(steps, 0.5), at(steps, 0.95), steps.getLast(), steps.stream().mapToDouble(d -> d).sum(), ms);
    }

    static double at(List<Double> l, double share) { return l.get((int) (l.size() * share)); }

    static double place() { return view.heights.before(view.firstVisible()) - view.firstOffset(); }

    static void notch(boolean glide) {
        var px = 3 * Math.min(view.heights.average(), view.getHeight() / RowList.LINES);
        var units = glide ? ScrollEvent.VerticalTextScrollUnits.LINES : ScrollEvent.VerticalTextScrollUnits.NONE;
        Event.fireEvent(view, new ScrollEvent(ScrollEvent.SCROLL, 50, 5, 50, 5, false, false, false, false, false, false, 0, px, 0, px,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0, units, glide ? 3 : 0, 0, null));
    }
}
