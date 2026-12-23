package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.Search;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ListView;

import java.util.ArrayList;
import java.util.List;

/** The left pane: every conversation, newest activity first, filtered by the search box. */
final class ChatList {

    final ObservableList<ChatRow> rows = FXCollections.observableArrayList();
    final FilteredList<ChatRow> shown = new FilteredList<>(rows);
    final ListView<ChatRow> view = new ListView<>(shown);

    ChatList(ChatData data) {
        view.getStyleClass().add("chat-list");
        view.setFocusTraversable(false);
        view.setCellFactory(v -> new ChatCell(data));
        view.setMinWidth(300);
        view.setPrefWidth(380);
        refilter();
    }

    /** An archived chat gone to from a notice or a number: shown although archived. */
    String held;

    /** True while the list picks its first chat by itself: that is not a person choosing it. */
    boolean auto;

    private void first() {
        if (shown.isEmpty()) return;
        auto = true;
        view.getSelectionModel().select(0);
        auto = false;
    }

    /** Chats a message or call arrived in since the last reload: their last line is read again. */
    final java.util.Set<String> changed = new java.util.HashSet<>();

    /** Keeps the selected chat selected across a reload. */
    void show(List<ChatRow> all) {
        var keep = selected();
        if (started != null && all.stream().anyMatch(r -> r.is(started.jid))) started = null;
        if (started != null) { all = new ArrayList<>(all); all.addFirst(started); }
        keepSnippets(all);
        if (Sync.equal(rows, all, ChatRow::same)) return;
        // nothing selected while rows change place, or the row now standing there would be opened; the place on screen stays, a list being scrolled must not jump back
        view.getSelectionModel().clearSelection();
        Sync.to(rows, all, ChatRow::same);
        if (keep == null) first();
        else for (var i = 0; i < shown.size(); i++) if (shown.get(i).is(keep.jid)) { view.getSelectionModel().select(i); break; }
    }

    /** A chat begun from a number in a message: listed here until it has messages of its own. */
    ChatRow started;

    void start(ChatRow row) {
        if (started != null) rows.remove(started);
        started = row;
        rows.addFirst(row);
    }

    /** A reloaded row keeps the line already read, and is not read again unless its chat changed. */
    private void keepSnippets(List<ChatRow> all) {
        var old = new java.util.HashMap<String, ChatRow>();
        for (var r : rows) for (var j : r.jids) old.putIfAbsent(j, r);
        for (var r : all) {
            var was = old.get(r.jid);
            if (was == null) continue;
            r.snippet = was.snippet;
            r.asked = was.snippet != null && was.lastTs == r.lastTs && r.jids.stream().noneMatch(changed::contains);
        }
        changed.clear();
    }

    void select(String jid) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).is(jid)) {
                view.getSelectionModel().select(i);
                Flows.reveal(view, i);
                return;
            }
        }
    }

    String needle = "";
    /** Which chip is on: "all", "unread", "groups", "archived" or "list:" and a list's name. Archived chats are in the last one only, and in a search. */
    String chip = "all";

    void filter(String text) {
        needle = text == null ? "" : text.strip();
        refilter();
    }

    void chip(String which) {
        chip = which;
        refilter();
    }

    private void refilter() {
        var keep = selected();
        var t = Search.of(needle);
        // with tens of thousands of rows the selection model works through every change one by one: nothing selected while they change
        view.getSelectionModel().clearSelection();
        shown.setPredicate(r -> r.matches(t) && (chip.equals("archived") ? r.archived : !r.archived || !t.empty() || r.is(held))
                && switch (chip) { case "unread" -> r.unread > 0 || r.marked; case "groups" -> r.group; default -> !chip.startsWith("list:") || r.lists.contains(chip.substring(5)); });
        if (keep != null && shown.contains(keep)) select(keep.jid);
        else first();
    }

    void move(int by) {
        if (shown.isEmpty()) return;
        var sm = view.getSelectionModel();
        var i = Math.max(0, Math.min(shown.size() - 1, sm.getSelectedIndex() + by));
        sm.select(i);
        Flows.reveal(view, i);
    }

    ChatRow selected() {
        return view.getSelectionModel().getSelectedItem();
    }
}
