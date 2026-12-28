package chatsgate.whatsappfx.ui.chat;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;

/**
 * A round avatar the way WhatsApp draws it: the chat's profile picture or group icon cropped to a circle, and until one is there (or
 * when there is none, or it is hidden from us) the default silhouette, a person or, for a group, two people, on a grey disc.
 */
final class Avatar extends StackPane {

    /** Kept for the sender names in a group, which are coloured per person. */
    static final String[] COLORS = {"#2f8f7a", "#3b7dd8", "#c0607a", "#b9853a", "#7a62c9", "#4b9a4f", "#c46a3c"};
    static final Color DISC = Color.web("#6a7175");
    static final Color FIGURE = Color.web("#d1d7db");

    private final double size;
    private final Pictures pictures;
    private final Circle back;
    private final Group person;
    private final Group people;
    private final ImageView photo = new ImageView();
    /** The chat this avatar is showing now; a picture that arrives for another one (the cell was reused) is ignored. */
    private String shown;
    private boolean sharp;

    Avatar(double size, Pictures pictures) {
        this.size = size;
        this.pictures = pictures;
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        setAlignment(Pos.CENTER);
        back = new Circle(size / 2, DISC);
        back.getStyleClass().add("avatar-disc");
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
        getChildren().addAll(back, figures, photo);
    }

    /** A head and shoulders, {@code dx} of the size to the side, {@code scale} of the full figure. */
    private Group figure(double dx, double scale) {
        var head = new Circle(size * (0.5 + dx), size * (0.5 - 0.12 * scale), size * 0.15 * scale, FIGURE);
        var body = new Ellipse(size * (0.5 + dx), size * (0.5 + 0.30 + (1 - scale) * 0.1), size * 0.30 * scale, size * 0.22 * scale);
        body.setFill(FIGURE);
        head.getStyleClass().add("avatar-figure");
        body.getStyleClass().add("avatar-figure");
        return new Group(body, head);
    }

    /** {@code label} is no longer drawn (the silhouette replaces the initials) and stays only so callers need not change. */
    /** A sharper picture of the same person, once it has been fetched. */
    void sharper(javafx.scene.image.Image img) {
        sharp = true;
        photo.setImage(img);
        photo.setVisible(true);
    }

    Avatar set(String label, String jid, boolean group) {
        shown = jid;
        sharp = false;
        photo.setVisible(false);
        photo.setImage(null);
        person.setVisible(!group);
        people.setVisible(group);
        if (pictures != null && jid != null) {
            pictures.load(jid, img -> {
                if (jid.equals(shown) && !sharp) {
                    photo.setImage(img);
                    photo.setVisible(true);
                }
            });
        }
        return this;
    }
}
