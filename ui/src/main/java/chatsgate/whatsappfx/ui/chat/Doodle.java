package chatsgate.whatsappfx.ui.chat;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import module java.base;

/**
 * The wallpaper behind the messages: our own line doodles (drawn here, nothing copied) in a faint ink on the wall colour, one 360 px
 * tile repeated. Each doodle keeps inside its cell of a 5 x 5 grid, so the tile has no seams. Drawn at twice the size for sharp lines.
 */
final class Doodle {

    static final double TILE = 360, CELL = TILE / 5, SCALE = 2;

    /** Little pictures in a 24 x 24 box, strokes only. */
    static final List<String> SHAPES = List.of(
            "M4 6h16a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-9l-4 3v-3H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z",
            "M12 20C5 15 3 11 4.5 8 6 5 10 5.5 12 8.5 14 5.5 18 5 19.5 8 21 11 19 15 12 20z",
            "M12 3l2.6 6 6.4.3-5 4 1.8 6.3-5.8-3.6-5.8 3.6 1.8-6.3-5-4 6.4-.3z",
            "M15 4a8 8 0 1 0 5 12 6.5 6.5 0 1 1-5-12z",
            "M5 19C5 10 11 5 20 5c0 9-6 14-15 14zM5 19l8-8",
            "M9 17.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0zM9 17.5V6l10-2v11.5M19 15.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z",
            "M3 11l18-7-6 16-4-7zM11 13l10-9",
            "M5 9h11v5a5 5 0 0 1-5 5H10a5 5 0 0 1-5-5zM16 11h2a2 2 0 0 1 0 4h-2M8 3c0 1.5 1.5 1.5 1.5 3M12 3c0 1.5 1.5 1.5 1.5 3",
            "M12 3a9 9 0 1 0 .01 0zM12 7v5l3 2",
            "M3 6h18v12H3zM3 6l9 7 9-7",
            "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9V16h7v-2.1A6 6 0 0 0 12 3z",
            "M4 8h3l2-2h6l2 2h3v11H4zM12 10a3.5 3.5 0 1 0 .01 0z",
            "M7 18a4 4 0 0 1 0-8 5 5 0 0 1 9.6-1.4A4.5 4.5 0 0 1 17 18z",
            "M12 3a9 9 0 1 0 .01 0zM9 10v.5M15 10v.5M8 14.5q4 3.5 8 0",
            "M12 12a2 2 0 1 0 .01 0zM12 10a3 3 0 1 1 0-6 3 3 0 1 1 0 6zM14 12a3 3 0 1 1 6 0 3 3 0 1 1-6 0zM12 14a3 3 0 1 1 0 6 3 3 0 1 1 0-6zM10 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0z",
            "M4 11l8-7 8 7M6 9.5V20h12V9.5M10 20v-5h4v5",
            "M12 8a4 4 0 1 0 .01 0zM12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8",
            "M6 3h9l4 4v14H6zM15 3v4h4M9 12h7M9 16h5",
            "M7 4h10v16l-5-4-5 4z",
            "M3 17l5-6 4 4 3-3 6 5M3 20h18");

    private Doodle() {}

    /** The wall colour with the doodles over it, for the pane behind the messages. */
    static Background background(Color wall, Color ink) {
        var tile = tile(ink);
        return new Background(new BackgroundFill[]{new BackgroundFill(wall, null, null)},
                new BackgroundImage[]{new BackgroundImage(tile, BackgroundRepeat.REPEAT, BackgroundRepeat.REPEAT, BackgroundPosition.DEFAULT,
                        new BackgroundSize(TILE, TILE, false, false, false, false))});
    }

    static Image tile(Color ink) {
        var c = new Canvas(TILE * SCALE, TILE * SCALE);
        var g = c.getGraphicsContext2D();
        g.scale(SCALE, SCALE);
        g.setStroke(ink);
        g.setLineWidth(1.35);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);
        var rnd = new Random(20261207L);
        var n = 0;
        for (var row = 0; row < 5; row++)
            for (var col = 0; col < 5; col++) {
                var size = 22 + rnd.nextDouble() * 8;
                var slack = (CELL - size * 1.3) / 2;
                var x = col * CELL + CELL / 2 + (rnd.nextDouble() * 2 - 1) * slack;
                var y = row * CELL + CELL / 2 + (rnd.nextDouble() * 2 - 1) * slack;
                g.save();
                g.translate(x, y);
                g.rotate(rnd.nextDouble() * 50 - 25);
                g.scale(size / 24, size / 24);
                g.translate(-12, -12);
                g.setLineWidth(1.35 * 24 / size);
                g.beginPath();
                g.appendSVGPath(SHAPES.get((n++ * 7 + row) % SHAPES.size()));
                g.stroke();
                g.restore();
            }
        var p = new SnapshotParameters();
        p.setFill(Color.TRANSPARENT);
        return c.snapshot(p, null);
    }
}
