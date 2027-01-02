package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;

/**
 * A round avatar the way WhatsApp draws it: the chat's profile picture or group icon cropped to a circle, and until one is there (or
 * when there is none, or it is hidden from us) the initials of the name on a coloured disc; a chat known only by its number has the
 * silhouette of a person, or of two for a group, on such a disc.
 */
final class Avatar extends StackPane {

    /** Kept for the sender names in a group, which are coloured per person. */
    static final String[] COLORS = {"#2f8f7a", "#3b7dd8", "#c0607a", "#b9853a", "#7a62c9", "#4b9a4f", "#c46a3c"};
    /** Discs behind the initials, dark enough for white on them in either theme. */
    private static final Color[] DISCS = java.util.stream.Stream.of("#964b40", "#524396", "#0f6e66", "#2a5d8f", "#8a3a6b", "#2f6b3a", "#9a5b24", "#66662a")
            .map(Color::web).toArray(Color[]::new);
    private static final Color FIGURE = Color.web("#ffffff", 0.85);

    private final double size;
    private final Pictures pictures;
    private final Circle back;
    private final Group person;
    private final Group people;
    private final Text letters = new Text();
    private final ImageView photo = new ImageView();
    /** The chat this avatar is showing now; a picture that arrives for another one (the cell was reused) is ignored. */
    private String shown;

    Avatar(double size, Pictures pictures) {
        this.size = size;
        this.pictures = pictures;
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        setAlignment(Pos.CENTER);
        back = new Circle(size / 2);
        letters.setFill(Color.WHITE);
        letters.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, size * 0.38));
        letters.setBoundsType(TextBoundsType.VISUAL);
        person = figure(0, 1.0);
        people = new Group(figure(-0.17, 0.78), figure(0.17, 0.78));
        photo.setFitWidth(size);
        photo.setFitHeight(size);
        photo.setPreserveRatio(false);
        photo.setSmooth(true);
        photo.setClip(new Circle(size / 2, size / 2, size / 2));
        photo.setVisible(false);
        photo.setManaged(false);
        // one clip for the figures: nothing of a shoulder sticks out past the disc
        var figures = new javafx.scene.layout.Pane(person, people);
        figures.setPrefSize(size, size);
        figures.setMaxSize(size, size);
        figures.setClip(new Circle(size / 2, size / 2, size / 2));
        getChildren().addAll(back, figures, letters, photo);
    }

    /** A head and shoulders, {@code dx} of the size to the side, {@code scale} of the full figure. */
    private Group figure(double dx, double scale) {
        var head = new Circle(size * (0.5 + dx), size * (0.5 - 0.12 * scale), size * 0.15 * scale, FIGURE);
        var body = new Ellipse(size * (0.5 + dx), size * (0.5 + 0.30 + (1 - scale) * 0.1), size * 0.30 * scale, size * 0.22 * scale);
        body.setFill(FIGURE);
        return new Group(body, head);
    }

    /** The first letter of each of the first two words that have one: "~Corner Bakery" is CB. Empty for a bare number. */
    static String initials(String name) {
        var out = new StringBuilder();
        var found = 0;
        for (var word : name == null ? new String[0] : name.split("\\s+")) {
            var letter = word.codePoints().filter(Character::isLetter).findFirst();
            if (letter.isEmpty()) continue;
            out.appendCodePoint(Character.toUpperCase(letter.getAsInt()));
            if (++found == 2) break;
        }
        return out.toString();
    }

    /** The disc's colour goes by the chat's address, so one chat keeps its colour wherever it is drawn. */
    Avatar set(String label, String jid, boolean group) {
        shown = jid;
        photo.setVisible(false);
        photo.setImage(null);
        back.setFill(DISCS[Math.floorMod(String.valueOf(jid).hashCode(), DISCS.length)]);
        var text = initials(label);
        letters.setText(text);
        person.setVisible(!group && text.isEmpty());
        people.setVisible(group && text.isEmpty());
        if (pictures != null && jid != null) {
            pictures.load(jid, img -> {
                if (jid.equals(shown)) {
                    photo.setImage(img);
                    photo.setVisible(true);
                }
            });
        }
        return this;
    }
}
