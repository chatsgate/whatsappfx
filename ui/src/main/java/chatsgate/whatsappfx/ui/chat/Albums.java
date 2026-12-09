package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;

/**
 * Photos and videos sent together shown as one bubble (PRP 0020), as WhatsApp does: those that name the same album message (two or
 * more), or, from senders that name none, four or more without captions in a row within a minute of each other. The list the window
 * shows holds one row per album (a copy of its first message, the members in {@code album}); {@link #flat} gives the messages back.
 */
final class Albums {

    static final int NAMED = 2, UNNAMED = 4;
    static final long GAP_S = 60;

    private Albums() {}

    /** The id of the album message a media message belongs to, or null. */
    static String idOf(JsonObject body) {
        var link = obj(obj(body, "messageContextInfo"), "messageAssociation");
        return "MEDIA_ALBUM".equals(str(link, "associationType")) ? str(obj(link, "parentMessageKey"), "ID") : null;
    }

    /** Every message, album members in their places. */
    static List<Msg> flat(List<Msg> rows) {
        var out = new ArrayList<Msg>(rows.size());
        for (var m : rows) if (m.album().isEmpty()) out.add(m); else out.addAll(m.album());
        return out;
    }

    /** The row that shows message {@code id}, or -1. */
    static int rowOf(List<Msg> rows, String id) {
        for (var i = 0; i < rows.size(); i++)
            for (var m : members(rows.get(i))) if (Objects.equals(m.id(), id)) return i;
        return -1;
    }

    static List<Msg> members(Msg row) {
        return row.album().isEmpty() ? List.of(row) : row.album();
    }

    /** Oldest first, flat or already grouped. */
    static List<Msg> group(List<Msg> in) {
        var all = flat(in);
        var out = new ArrayList<Msg>(all.size());
        for (var i = 0; i < all.size(); ) {
            var first = all.get(i);
            var j = i + 1;
            if (media(first)) while (j < all.size() && together(all.get(j - 1), all.get(j))) j++;
            if (j - i >= (first.albumId() == null ? UNNAMED : NAMED)) out.add(row(all.subList(i, j)));
            else out.addAll(all.subList(i, j));
            i = j;
        }
        return out;
    }

    private static boolean media(Msg m) {
        return m.id() != null && !m.deleted() && m.pic() != null && ("image".equals(m.pic().kind()) || "video".equals(m.pic().kind()));
    }

    private static boolean together(Msg a, Msg b) {
        if (!media(a) || !media(b) || !a.runKey().equals(b.runKey()) || !Times.date(a.ts()).equals(Times.date(b.ts()))) return false;
        if (a.albumId() != null || b.albumId() != null) return Objects.equals(a.albumId(), b.albumId());
        return blank(a.text()) && blank(b.text()) && b.quoteId() == null && b.ts() - a.ts() <= GAP_S;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** One row for them: the only caption when there is just one, everyone's reactions, a star when any has one. */
    static Msg row(List<Msg> members) {
        var captions = members.stream().map(Msg::text).filter(t -> !blank(t)).toList();
        var reactions = new ArrayList<String>();
        members.forEach(m -> reactions.addAll(m.reactions()));
        return members.getFirst().copy().album(new ArrayList<>(members)).text(captions.size() == 1 ? captions.getFirst() : "")
                .reactions(reactions).starred(members.stream().anyMatch(Msg::starred));
    }
}
