package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Search;

/** One conversation in the left list. The snippet is filled lazily, when the row is first drawn. */
final class ChatRow {

    final String jid, name, phone;
    final boolean group;
    /** WhatsApp Business labels (an imported backup), shown before the last line. */
    String labels;
    final long lastTs;
    /** The count waiting, when it was pinned (0: not), and "mark as unread": set after construction, and by what happens here. */
    long unread, pinned;
    boolean marked, archived;
    /** Names of the lists (labels) it is on. */
    java.util.List<String> lists = java.util.List.of();
    volatile String snippet;
    volatile boolean asked;

    /** What a search reads: the shown name and the other one (WhatsApp's, when the address book's is shown), folded once. */
    private final String folded;

    ChatRow(String jid, String name, String phone, boolean group, long lastTs, long unread) {
        this(jid, name, null, phone, group, lastTs, unread);
    }

    ChatRow(String jid, String name, String alias, String phone, boolean group, long lastTs, long unread) {
        this.jid = jid;
        this.name = name;
        this.phone = phone;
        this.group = group;
        this.lastTs = lastTs;
        this.unread = unread;
        this.folded = Search.fold(alias == null ? name : name + "\n" + alias);
    }

    String line() {
        var said = snippet == null ? "" : snippet;
        return labels == null ? said : "[" + labels + "] " + said;
    }

    boolean matches(Search s) {
        return s.empty() || s.text(folded) || s.text(jid) || !group && s.number(phone);
    }
}
