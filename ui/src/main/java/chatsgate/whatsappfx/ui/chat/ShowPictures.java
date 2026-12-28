package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;

import module java.base;

/**
 * Show pictures (PRP 0019). Pictures stay as WhatsApp's small thumbnail (or a card) until fetched; this fetches every photo and sticker
 * of the loaded messages at once, a few at a time, and puts each in its bubble as it arrives. The bar over the messages says how many
 * are not shown; Shift+F8 or its button shows them, and stops them while they come. Once asked, messages loaded later (F8, new ones)
 * are fetched too, until another chat is opened; "Always" on the bar (per chat, stored, off by default; also in the chat's menu) asks by
 * itself whenever the chat opens.
 * Videos are left as they are. The size limit of Settings holds (a bigger picture is left for a click), and nothing is fetched while
 * WhatsApp is not connected or in a chat whose attachments were turned off; the bar and the status line say which. FX thread.
 */
final class ShowPictures {

    /** Where every window gets its pictures: the index and the connector; a fake in the headless previews. */
    static Function<ChatData, PicSource> SOURCE = IndexPics::new;

    final MessagePane pane;
    final PicBar bar = new PicBar();
    final AlwaysPictures always;
    PicSource source;
    Consumer<String> say = t -> {};
    private PicRun run;
    String jid;
    /** This chat's pictures are being fetched as they load: asked for this time, or always. Off again on Stop or another chat. */
    boolean on;
    /** What the runs found in this chat, by message id: the picture with its file, or with "expired" / "failed". */
    final Map<String, Pic> found = new HashMap<>();
    private boolean due, wasRunning;

    ShowPictures(MessagePane pane) {
        this.pane = pane;
        always = new AlwaysPictures(pane.data.hub.account);
        source = SOURCE.apply(pane.data);
        pane.items.addListener((ListChangeListener<Msg>) c -> later());
        bar.action.setOnAction(e -> toggle());
        bar.always.setOnAction(e -> always(bar.always.isSelected()));
    }

    /** Another fetcher (the tests' fake); a run under way is dropped. */
    void source(PicSource s) {
        if (run != null) run.close();
        run = null;
        source = s;
    }

    /** A chat was opened: what was under way stops; its pictures are fetched at once when it is an always-chat. */
    void open(String chat) {
        wasRunning = false;
        if (run != null) run.cancel();
        found.clear();
        jid = chat;
        on = always.any(pane.jids);
        refresh();
    }

    /** Shift+F8 and the bar's button: show them all, or stop while they come. */
    void toggle() {
        if (running()) stop();
        else show();
    }

    void show() {
        if (jid == null) return;
        on = true;
        if (!fetch(true)) {
            var c = count();
            say.accept(c[0] > 0 ? "" : c[2] + c[3] == 0 ? "Every picture in the loaded messages is shown"
                    : "Nothing more to fetch: " + c[2] + " no longer on WhatsApp, " + c[3] + " over the size limit (a click opens one)");
        }
        refresh();
    }

    void stop() {
        on = false;
        var r = run;
        wasRunning = false;
        say.accept("Stopped: " + r.done + " of " + r.total + " pictures shown");
        r.cancel();
    }

    void always(boolean v) {
        if (jid == null) return;
        always.set(jid, v);
        if (!v) for (var j : pane.jids) always.set(j, false);
        say.accept(v ? "Pictures are always shown in this chat" : "Pictures in this chat are shown when asked" + Keys.say(" (" + PicBar.KEY + ")", ""));
        if (v) show();
        refresh();
    }

    boolean running() { return run != null && run.running(); }

    long cap() { return pane.data.hub.config.maxAttachmentMb() * 1024L * 1024L; }

    private PicRun run() {
        if (run == null) {
            run = new PicRun(source, Platform::runLater);
            run.got = this::got;
            run.changed = this::changed;
        }
        return run;
    }

    /** Starts the ones not shown and not tried yet (with {@code retry}, the failed ones again). True when there was any. */
    private boolean fetch(boolean retry) {
        var want = new ArrayList<Pic>();
        for (var m : Albums.flat(pane.items)) {
            var p = m.pic();
            if (!PicRun.fetchable(p, cap()) || (run != null && run.busy(p.id()))) continue;
            var f = found.get(p.id());
            if (f == null || (retry && "failed".equals(f.state()))) want.add(p);
        }
        if (!want.isEmpty()) run().start(jid, want);
        return !want.isEmpty();
    }

    private void later() {
        if (due) return;
        due = true;
        Platform.runLater(() -> { due = false; scan(); });
    }

    /** After the messages changed: what was found goes onto messages loaded again, and new ones are fetched while on. */
    private void scan() {
        for (var p : List.copyOf(found.values())) patch(p);
        if (on && jid != null) fetch(false);
        refresh();
    }

    private void got(Pic p) {
        if (!pane.shows(p.chat())) return;
        found.put(p.id(), p);
        patch(p);
    }

    /** The message showing this picture gets the new one (its file, or its mark); the list stays at its end when it was there. */
    private void patch(Pic p) {
        var items = pane.items;
        var i = Albums.rowOf(items, p.id());
        if (i < 0) return;
        var row = items.get(i);
        var members = new ArrayList<>(Albums.members(row));
        for (var k = 0; k < members.size(); k++) {
            var m = members.get(k);
            if (m.pic() == null || !p.id().equals(m.pic().id()) || m.pic().file() != null || Objects.equals(m.pic().state(), p.state()) && p.file() == null) continue;
            var atEnd = pane.view.lastVisible() >= items.size() - 1;
            members.set(k, m.copy().pic(p));
            items.set(i, row.album().isEmpty() ? members.getFirst() : row.copy().album(members).pic(members.getFirst().pic()));
            if (atEnd) pane.end.hold();
            return;
        }
    }

    private void changed() {
        var r = run;
        var now = running();
        if (wasRunning && !now) say.accept(summary(r));
        if (!now && r.stopped != null) on = false;
        wasRunning = now;
        refresh();
    }

    static String summary(PicRun r) {
        if (r.stopped != null) return "Pictures not downloaded: " + r.stopped;
        var s = r.done + (r.done == 1 ? " picture shown" : " pictures shown");
        if (r.gone > 0) s += ", " + r.gone + " no longer on WhatsApp";
        if (r.failed > 0) s += ", " + r.failed + " could not be downloaded" + Keys.say(" (" + PicBar.KEY + " tries again)", "");
        return s;
    }

    /** Of the loaded messages' photos and stickers without a file: not shown (fetchable), of those failed, gone, over the limit. */
    int[] count() {
        int unshown = 0, failed = 0, gone = 0, big = 0;
        for (var m : Albums.flat(pane.items)) {
            var p = m.pic();
            if (p == null || !p.still() || p.file() != null || p.id() == null) continue;
            var f = found.get(p.id());
            var state = f != null ? f.state() : p.state();
            if ("expired".equals(state)) gone++;
            else if (PicRun.tooBig(p, cap())) big++;
            else { unshown++; if ("failed".equals(state)) failed++; }
        }
        return new int[]{unshown, failed, gone, big};
    }

    void refresh() {
        var c = count();
        var now = running();
        bar.show(jid != null && (now || c[0] > 0));
        bar.always.setSelected(always.any(pane.jids));
        if (now) {
            var r = run;
            var over = r.done + r.gone + r.failed;
            bar.set("Showing pictures: " + over + " of " + r.total + " …", "Stop", r.total == 0 ? 0 : over / (double) r.total);
        } else if (c[0] > 0) {
            bar.set(words(c), c[1] == c[0] ? "Try again (" + c[0] + ")" : "Show pictures (" + c[0] + ")", -1);
        }
    }

    /** Short, so it fits the bar: "7 pictures not shown · 1 failed · 1 expired · 1 over 50 MB" (the tooltip says what each means). */
    String words(int[] c) {
        var s = c[0] + (c[0] == 1 ? " picture not shown" : " pictures not shown");
        if (run != null && run.stopped != null) return s + ": " + run.stopped;
        if (c[1] > 0) s += " · " + c[1] + " failed";
        if (c[2] > 0) s += " · " + c[2] + " expired";
        if (c[3] > 0) s += " · " + c[3] + " over " + pane.data.hub.config.maxAttachmentMb() + " MB";
        return s;
    }

    void close() {
        pane.closed = true;
        if (run != null) run.close();
        Thumbs.release();
    }
}
