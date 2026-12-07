package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

import static chatsgate.whatsappfx.ui.chat.ChatShots.fx;

/** PRP 0018: the chat list's rows as drawn, for the checks of ListPreview. */
public final class ListShots {

    private ListShots() {}

    /**
     * Every drawn row: name as shown | last line as shown | the last line's height | how tall its words would be at that width
     * (more than the height: a second line) | how wide they are against the room they have.
     */
    public static List<String> rows(Hub h) throws Exception {
        return fx(() -> ChatWindow.current(h).list.view.lookupAll(".list-cell").stream()
                .filter(n -> n instanceof ChatCell c && c.getItem() != null && c.isVisible())
                .map(n -> {
                    var c = (ChatCell) n;
                    var s = c.snippet;
                    return c.name.shown() + " | " + s.shown() + " | " + s.getHeight() + " | " + s.flow.prefHeight(s.flow.getWidth()) + " | "
                            + Math.round(s.flow.prefWidth(-1)) + "/" + Math.round(s.getWidth());
                }).toList());
    }

    /** The open chat's title as shown. */
    public static String title(Hub h) throws Exception { return fx(() -> ChatWindow.current(h).pane.title.shown()); }

    /** Opens the chat row's snippets: asks for every row's last line now, as scrolling past them would. */
    public static void select(Hub h, String jid) throws Exception { fx(() -> { ChatWindow.current(h).list.select(jid); return null; }); ChatShots.settle(h); }
}
