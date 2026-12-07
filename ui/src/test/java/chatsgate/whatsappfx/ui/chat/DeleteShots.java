package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** Delete for everyone in the message menu: what the menu offers for a message, and a delete the connector refuses. */
public final class DeleteShots {

    private DeleteShots() {}

    static Msg msg(Hub h, String words) {
        return ChatWindow.current(h).pane.items.stream().filter(m -> m.text() != null && m.text().contains(words)).findFirst().orElseThrow();
    }

    /** The labels of the menu that message's right click opens. */
    public static List<String> menu(Hub h, String words) throws Exception {
        return fx(() -> MessageMenu.of(ChatWindow.current(h), msg(h, words)).getItems().stream().map(i -> i.getText()).filter(Objects::nonNull).toList());
    }

    /** The same message as sent just now, so it is within WhatsApp's time for deleting. */
    public static List<String> menuIfRecent(Hub h, String words) throws Exception {
        return fx(() -> MessageMenu.of(ChatWindow.current(h), msg(h, words).copy().ts(System.currentTimeMillis() / 1000 - 60)).getItems().stream()
                .map(i -> i.getText()).filter(Objects::nonNull).toList());
    }

    /** Deletes it with no connector behind the app: the status line must say it failed, and the message stays. */
    public static String refused(Hub h, String words) throws Exception {
        fx(() -> { ChatWindow.current(h).deleteForEveryone(msg(h, words)); return null; });
        for (var i = 0; i < 40 && fx(() -> ChatWindow.current(h).status.getText()).contains("…"); i++) Thread.sleep(250);
        return fx(() -> ChatWindow.current(h).status.getText() + " | still there: " + ChatWindow.current(h).pane.items.stream().anyMatch(m -> m.text() != null && m.text().contains(words) && !m.deleted()));
    }
}
