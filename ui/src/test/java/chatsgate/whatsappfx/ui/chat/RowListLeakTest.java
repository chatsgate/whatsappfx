package chatsgate.whatsappfx.ui.chat;

import javafx.collections.*;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.*;

import module java.base;

import static chatsgate.whatsappfx.ui.Leaks.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** How the list behaves in a window (PRP 002V); named LeakTest to run with the other window tests, -Pheadless. */
class RowListLeakTest {

    /** A row as high as its number says: 20 to 109, another height at another width. */
    static final class Bar extends Row<Integer> {
        final Region r = new Region();
        static int filled;

        Bar() { setStyle("-fx-padding: 0;"); }

        @Override void show(Integer n) {
            if (n == null) { setGraphic(null); return; }
            filled++;
            r.setPrefHeight(20 + Math.floorMod(n * 37, 90));
            setGraphic(r);
        }
    }

    ObservableList<Integer> items;
    RowList<Integer> list;
    Stage stage;

    @BeforeEach
    void open() throws Exception {
        assumeTrue(headless(), "a window is opened: only with -Pheadless");
        start();
        fx(() -> {
            items = FXCollections.observableArrayList(IntStream.range(0, 1000).boxed().toList());
            list = new RowList<>(items, false, l -> new Bar());
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(list), 300, 500));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception { if (stage != null) fx(() -> { stage.close(); return null; }); }

    /** The rows stand on each other without a gap, from the upper edge to the lower, each with its item. */
    void sound(String when) {
        list.layout();
        var rows = list.getChildrenUnmodifiable().stream().filter(n -> n instanceof Bar b && b.isVisible()).map(n -> (Bar) n).sorted(Comparator.comparingInt(b -> b.index)).toList();
        assertFalse(rows.isEmpty(), when);
        assertTrue(rows.getFirst().getLayoutY() <= 0, when);
        for (var i = 0; i < rows.size(); i++) {
            var b = rows.get(i);
            assertEquals(items.get(b.index), b.getItem(), when);
            assertEquals(20 + Math.floorMod(b.getItem() * 37, 90), b.getHeight(), 1, when);
            assertEquals(b.index == list.selectedIndex(), b.isSelected(), when);
            if (i > 0) {
                assertEquals(rows.get(i - 1).index + 1, b.index, when);
                assertEquals(rows.get(i - 1).getLayoutY() + rows.get(i - 1).getHeight(), b.getLayoutY(), 0.6, when);
            }
        }
        var last = rows.getLast();
        assertTrue(last.getLayoutY() + last.getHeight() >= list.getHeight() - 0.6 || last.index == items.size() - 1 && rows.getFirst().index == 0, when + ": empty room below");
        assertTrue(list.getChildrenUnmodifiable().size() <= rows.size() + Rows.SPARE + 1, when + ": " + list.getChildrenUnmodifiable().size() + " made for " + rows.size());
    }

    @Test
    void anyChangeLeavesASoundList() throws Exception {
        fx(() -> {
            var r = new Random(11);
            for (var step = 0; step < 1500; step++) {
                var n = items.size();
                var what = r.nextInt(11);
                switch (what) {
                    case 0 -> list.scrollTo(r.nextInt(n + 1));
                    case 1 -> list.pixels(r.nextInt(60_000) - 30_000);
                    case 2, 3 -> list.pixels(r.nextInt(300) - 150);
                    case 4 -> items.add(r.nextInt(n + 1), 5000 + step);
                    case 5 -> items.addAll(0, List.of(9000 + step, 9001 + step, 9002 + step));
                    case 6 -> { if (n > 30) { var at = r.nextInt(n - 20); items.remove(at, at + r.nextInt(20)); } }
                    case 7 -> items.set(r.nextInt(n), 7000 + step);
                    case 8 -> { var i = r.nextInt(n); list.reveal(i); list.layout(); assertTrue(list.firstVisible() <= i && i <= list.lastVisible(), "revealed " + i); }
                    case 9 -> list.select(r.nextInt(n));
                    default -> list.bar.setValue(r.nextDouble());
                }
                sound("step " + step + ", " + what);
            }
            items.setAll(1, 2, 3);
            sound("three rows");
            assertFalse(list.bar.isVisible());
            items.clear();
            list.layout();
            assertTrue(list.getChildrenUnmodifiable().size() <= Rows.SPARE + 1);
            items.setAll(IntStream.range(0, 100).boxed().toList());
            sound("filled again");
            return null;
        });
    }

    @Test
    void whatIsReadStaysWhenRowsComeAbove() throws Exception {
        fx(() -> {
            list.scrollTo(500);
            list.pixels(7);
            list.layout();
            var item = items.get(list.firstVisible());
            var y = list.firstOffset();
            items.addAll(0, IntStream.range(2000, 2050).boxed().toList());
            items.remove(3, 9);
            list.layout();
            assertEquals(item, items.get(list.firstVisible()));
            assertEquals(y, list.firstOffset(), 0.6);
            list.scrollTo(0);
            list.layout();
            items.addFirst(4242);
            list.layout();
            assertEquals(0, list.firstVisible(), "at the top a new first row is seen");
            return null;
        });
    }

    @Test
    void theEndIsReachedAtOnceAndMovingFillsOnlyNewRows() throws Exception {
        fx(() -> {
            list.scrollTo(999);
            sound("end");
            assertTrue(list.atEnd());
            Bar.filled = 0;
            list.scrollTo(999);
            sound("end again");
            assertEquals(0, Bar.filled, "nothing new on screen");
            list.pixels(-60);
            list.layout();
            assertTrue(Bar.filled <= 4, "filled for 60 pixels: " + Bar.filled);
            list.pixels(1e7);
            sound("far below");
            assertTrue(list.atEnd());
            return null;
        });
    }

    @Test
    void aChosenRowMovesWithItsItemAndAClickChooses() throws Exception {
        fx(() -> {
            list.select(10);
            items.addAll(0, List.of(3001, 3002));
            assertEquals(12, list.selectedIndex());
            assertEquals(10, list.selected());
            items.remove(12);
            assertNull(list.selected());
            list.scrollTo(0);
            list.layout();
            var row = (Bar) list.lookupAll(".list-cell").stream().filter(n -> ((Bar) n).index == 1).findFirst().orElseThrow();
            Event.fireEvent(row.r, new MouseEvent(MouseEvent.MOUSE_PRESSED, 5, 5, 5, 5, MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, true, null));
            assertEquals(3002, list.selected());
            return null;
        });
    }

    /** Older rows come above in a list measured only in part; the bar at its end shows the last row, whole. */
    @Test
    void theBarReachesTheEndAndOlderRowsKeepWhatWasMeasured() throws Exception {
        fx(() -> {
            // the measured ones are low, those at the end high
            items.setAll(IntStream.range(0, 1000).mapToObj(i -> i < 900 ? 90 : 17).toList());
            for (var i = 0; i < 1000; i++) items.set(i, items.get(i) + 90 * i);
            list.scrollTo(0);
            list.layout();
            list.bar.setValue(1);
            sound("bar at its end");
            assertTrue(list.atEnd());
            list.scrollTo(300);
            list.layout();
            var was = list.heights.get(300);
            Bar.filled = 0;
            // the first row shown changes where the pages meet, as a message does that loses its day chip
            Sync.to(items, Stream.concat(IntStream.range(900_000, 900_051).boxed(), List.copyOf(items).stream().skip(1)).toList(), Integer::equals);
            sound("older rows above");
            assertEquals(was, list.heights.get(350));
            assertTrue(list.heights.get(51) > 0, "measured before, now far above");
            assertEquals(0, list.heights.get(50), "the changed one is measured anew");
            assertEquals(350, list.firstVisible());
            assertEquals(0, Bar.filled, "nothing on screen changed");
            return null;
        });
    }

    /** Held at the end, a row that grows or comes in leaves the list at its end in the same layout. */
    @Test
    void theEndIsKeptInTheSameLayout() throws Exception {
        fx(() -> {
            list.stick = true;
            list.layout();
            items.add(5);
            sound("one more");
            assertTrue(list.atEnd());
            var last = (Bar) list.lookupAll(".list-cell").stream().filter(n -> ((Bar) n).index == items.size() - 1).findFirst().orElseThrow();
            last.r.setPrefHeight(333);
            list.layout();
            assertEquals(333, last.getHeight(), 1);
            assertTrue(list.atEnd(), "cut by " + list.cut());
            list.bar.setValue(0.2);
            list.layout();
            assertFalse(list.atEnd(), "the bar leads away");
            return null;
        });
    }

    static void notch(RowList<?> on, double lines) {
        Event.fireEvent(on, new ScrollEvent(ScrollEvent.SCROLL, 50, 5, 50, 5, false, false, false, false, false, false, 0, lines * 13, 0, lines * 13,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.LINES, lines, 0, null));
    }

    double place() { return list.heights.before(list.firstVisible()) - list.firstOffset(); }

    /** The places the list stands at, frame by frame, until the glide is over. */
    List<Double> glided() throws Exception {
        var seen = new ArrayList<Double>();
        for (var i = 0; i < 400; i++) {
            if (fx(() -> { list.layout(); seen.add(place()); return list.glide.left == 0; })) return seen;
            Thread.sleep(8);
        }
        throw new AssertionError("still gliding: " + seen);
    }

    @Test
    void theWheelGlides() throws Exception {
        fx(() -> { list.layout(); notch(list, -3); return null; });
        var seen = glided();
        var moved = seen.getLast();
        assertEquals(100, moved, 0.6, "a notch");
        assertTrue(seen.stream().distinct().count() >= 4, "in steps: " + seen);
        assertEquals(seen.stream().sorted().toList(), seen, "never back");
        fx(() -> { notch(list, 3); notch(list, 3); return null; });
        assertEquals(0, glided().getLast(), 0.01, "the top is the end of it");
        // the other way at once, and a chosen place ends it
        fx(() -> { notch(list, -3); notch(list, 3); assertTrue(list.glide.left < 0); list.scrollTo(500); assertEquals(0, list.glide.left); return null; });
        assertEquals(500, fx(() -> { list.layout(); return list.firstVisible(); }));
    }

    /** It starts slowly, is fastest on the way and ends slowly; the way is the same in long frames and short ones. */
    @Test
    void theSpring() {
        for (var t : new double[]{1 / 240.0, 1 / 60.0, 1 / 20.0}) {
            var g = new Glide(null);
            g.left = 100;
            var steps = new ArrayList<Double>();
            for (var sum = 0.0; sum < 1; sum += t) steps.add(g.step(t));
            assertEquals(100, steps.stream().mapToDouble(s -> s).sum(), 0.01);
            assertTrue(steps.stream().allMatch(s -> s >= 0), "never back");
            if (t < 0.03) assertTrue(steps.getFirst() < Collections.max(steps) && steps.indexOf(Collections.max(steps)) > 0, "picks up speed: " + steps);
        }
    }

    /** A touch pad's many small steps, ever smaller: none is lost. */
    @Test
    void smallStepsAddUp() throws Exception {
        fx(() -> { list.layout(); return null; });
        var sum = 0.0;
        for (var lines = 0.9; lines > 0.02; lines *= 0.8) {
            var one = -lines;
            sum += lines * RowList.LINE;
            fx(() -> { notch(list, one); return null; });
            Thread.sleep(12);
        }
        assertEquals(sum, glided().getLast(), 0.6);
    }

    /** Gliding to the last row, the list is held there again; gliding away from it, it is not. */
    @Test
    void aGlideToTheEndIsHeldThere() throws Exception {
        var end = fx(() -> {
            var e = new EndHold(list);
            // it follows the list into its window, so the list has to come in after it
            stage.getScene().setRoot(new StackPane());
            ((StackPane) stage.getScene().getRoot()).getChildren().add(list);
            list.glide.moved = e::look;
            e.hold();
            return e;
        });
        glided();
        Thread.sleep(100);
        assertTrue(fx(() -> end.held() && list.atEnd()));
        fx(() -> { notch(list, 6); return null; });
        glided();
        Thread.sleep(100);
        assertFalse(fx(() -> end.held() || list.atEnd()));
        fx(() -> { notch(list, -20); return null; });
        glided();
        Thread.sleep(100);
        assertTrue(fx(() -> end.held()), "held again");
        fx(() -> { items.add(77); return null; });
        Thread.sleep(100);
        assertTrue(fx(() -> list.atEnd() && list.lastVisible() == items.size() - 1));
    }
}
