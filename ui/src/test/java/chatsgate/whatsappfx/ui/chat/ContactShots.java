package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import javafx.scene.image.Image;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** The contact card on a made-up person: naming, a name WhatsApp does not take (no connector here), the private note. */
public final class ContactShots {

    static ContactCard card;

    private ContactShots() {}

    public static void open(Hub h, String jid) throws Exception {
        fx(() -> { card = new ContactCard(ChatWindow.current(h), jid, null); card.stage.show(); return null; });
        waitFor("could not be asked");
    }

    static void waitFor(String words) throws Exception {
        for (var i = 0; i < 60 && !fx(() -> card.note.getText()).contains(words); i++) Thread.sleep(100);
    }

    public static Image snap() throws Exception {
        Thread.sleep(200);
        return fx(() -> { var r = card.stage.getScene().getRoot(); r.applyCss(); r.layout(); return card.stage.getScene().snapshot(null); });
    }

    public static void naming(String name) throws Exception {
        fx(() -> { card.save.fire(); card.newName.setText(name); return null; });
    }

    /** What the card says after Enter; the name field must still be there with what was typed. */
    public static String refused() throws Exception {
        fx(() -> { card.newName.getOnAction().handle(null); return null; });
        waitFor("Not saved");
        return fx(() -> card.note.getText() + " | still typed: " + (card.naming.isVisible() && !card.naming.isDisabled() ? card.newName.getText() : ""));
    }

    public static void note(String text) throws Exception { fx(() -> { card.notes.setText(text); return null; }); }

    public static String noteAfterReopening(Hub h, String jid) throws Exception {
        fx(() -> { card.stage.close(); return null; });
        open(h, jid);
        return fx(() -> card.notes.getText());
    }

    /** The group card with made-up members, as WhatsApp's answer would fill it. */
    public static Image group(Hub h) throws Exception {
        var card = fx(() -> { var c = new GroupCard(ChatWindow.current(h), "15550100077-1@g.us", "Weekend trip"); c.stage.show(); return c; });
        for (var i = 0; i < 60 && !fx(() -> card.note.getText()).contains("could not be asked"); i++) Thread.sleep(100);
        fx(() -> {
            card.fill(com.google.gson.JsonParser.parseString("{\"name\":\"Weekend trip\",\"topic\":\"Plans for the hills. Bring a torch.\",\"iAmAdmin\":true,\"members\":["
                    + "{\"jid\":\"a\",\"phone\":\"15550100001\",\"name\":\"Asha\",\"admin\":true},{\"jid\":\"b\",\"phone\":\"15550100032\",\"name\":\"Ben\"},"
                    + "{\"jid\":\"c\",\"phone\":\"15550100044\",\"me\":true}]}").getAsJsonObject());
            return null;
        });
        Thread.sleep(200);
        var shot = fx(() -> { var r = card.stage.getScene().getRoot(); r.applyCss(); r.layout(); return card.stage.getScene().snapshot(null); });
        fx(() -> { card.stage.close(); return null; });
        return shot;
    }

    public static void close() throws Exception { fx(() -> { card.stage.close(); return null; }); }
}
