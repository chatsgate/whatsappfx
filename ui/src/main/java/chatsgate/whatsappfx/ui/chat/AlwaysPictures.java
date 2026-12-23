package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;

import module java.base;

/**
 * The chats whose pictures are always shown (PRP 0019): one chat address per line in {@code show-pictures.txt} in the number's data
 * folder. Off for every chat until someone ticks "Always in this chat"; unticking it (on the bar, or in the chat's menu) takes the line
 * out again. Read once per window, written at each change. FX thread.
 */
final class AlwaysPictures {

    final Path file;
    private Set<String> chats;

    AlwaysPictures(String account) {
        this(Paths2.account(account).resolve("show-pictures.txt"));
    }

    AlwaysPictures(Path file) {
        this.file = file;
    }

    boolean has(String jid) {
        return jid != null && chats().contains(jid);
    }

    /** Asked for under any of one person's addresses. */
    boolean any(Collection<String> jids) {
        return jids.stream().anyMatch(this::has);
    }

    void set(String jid, boolean on) {
        if (jid == null || (on ? !chats().add(jid) : !chats().remove(jid))) return;
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, new TreeSet<>(chats));
        } catch (IOException e) {
            Log.warn("show-pictures.txt not saved: " + e.getMessage());
        }
    }

    private Set<String> chats() {
        if (chats != null) return chats;
        chats = new HashSet<>();
        try {
            if (Files.isRegularFile(file)) for (var l : Files.readAllLines(file)) if (!l.isBlank()) chats.add(l.strip());
        } catch (IOException e) {
            Log.warn("show-pictures.txt unreadable: " + e.getMessage());
        }
        return chats;
    }
}
