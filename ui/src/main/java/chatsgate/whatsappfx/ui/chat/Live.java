package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonObject;
import javafx.application.Platform;
import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.daemon.Calls;
import chatsgate.whatsappfx.daemon.ChatStates;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Mutes;
import chatsgate.whatsappfx.daemon.Pairs;
import chatsgate.whatsappfx.daemon.call.QuietTest;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * New messages as they arrive, for the whole life of the app (the chat window comes and goes): counts what came in
 * per chat in the index, passes each message to the open window, and raises one tray notice per few seconds for incoming
 * ones (with the chime, which the app adds). Opening a chat here marks nothing on the phone.
 */
public final class Live {

    static final long NOTICE_GAP_MS = 5000, MAX_AGE_S = 300;
    /** When this app started (seconds): a message sent before it raises no notice, however it arrives. */
    static final long STARTED_S = ProcessHandle.current().info().startInstant().map(java.time.Instant::getEpochSecond).orElse(System.currentTimeMillis() / 1000);

    /**
     * Whether an incoming message gets a notice: new here (not one already stored that WhatsApp sent again after a connector restart),
     * sent while the app runs, and recent (PRP 002A). Muting and the kind of message are decided by the caller.
     */
    static boolean recentAndNew(JsonObject d, boolean fresh, long nowS) {
        var ts = num(d, "ts");
        return fresh && ts >= STARTED_S && nowS - ts < MAX_AGE_S;
    }

    private static final Map<Hub, Live> ALL = new ConcurrentHashMap<>();

    final Hub hub;
    /** Unread counts are written in the order things happened, off the FX thread. */
    private final java.util.concurrent.ExecutorService counts =
            java.util.concurrent.Executors.newSingleThreadExecutor(Thread.ofVirtual().name("wa-unread").factory());

    private final Set<String> noticeFrom = new LinkedHashSet<>();
    private final Set<String> noticeChats = new LinkedHashSet<>();
    private int noticeCount;
    private String noticeText;
    private boolean noticeDue;

    private Live(Hub hub) { this.hub = hub; }

    /** The unread counts and notice gathering of one number (made on first ask). */
    public static Live of(Hub hub) {
        return ALL.computeIfAbsent(hub, Live::new);
    }

    /** How the app shows a notice: its title, its text, and the chat a click on it should open (null: just the chats). */
    public interface Notice {
        void show(String title, String text, String chat);
    }

    /** Hooks the hub; {@code notice} shows a tray notice. Call once at start. */
    public static void install(Hub hub, Notice notice) {
        var live = of(hub);
        hub.onChatState = chat -> Platform.runLater(() -> { var w = ChatWindow.current(hub); if (w != null) w.live(chat); });
        hub.onMessage = (d, fresh) -> {
            var chat = Json.str(d, "chat");
            if (chat == null || chat.equals("status@broadcast")) return;
            var addresses = Pairs.both(hub.index.db(), hub.account, chat);
            // the chat as the list has it: a person's two addresses are one chat, for the notice too
            var listed = Pairs.chat(hub.index.db(), hub.account, chat).getFirst();
            var incoming = !Boolean.TRUE.equals(bool(d, "fromMe")) && "live".equals(Json.str(d, "source"));
            var kind = Notable.of(d);
            // a muted chat counts its unread messages but raises no notice and no sound (index reads: not on the FX thread)
            var tell = incoming && recentAndNew(d, fresh, System.currentTimeMillis() / 1000) && kind != Notable.QUIET && !Mutes.muted(hub, chat)
                    && !QuietTest.covers(hub, chat) && !QuietTest.covers(hub, Json.str(d, "sender"));
            var from = tell ? Calls.callerName(hub, d) : null;
            var text = from == null ? null : kind == Notable.REACTION ? Notable.reaction(d) : preview(d);
            Platform.runLater(() -> {
                var w = ChatWindow.current(hub);
                var open = w != null && w.pane.jid != null && addresses.contains(w.pane.jid);
                var looking = open && w.stage.isFocused();
                // one already stored came again: it was counted the first time
                if (fresh && incoming && kind == Notable.CONTENT && !looking) live.count(() -> ChatStates.arrived(hub.index.db(), hub.account, chat));
                // answered from the phone or here: nothing in that chat is waiting any more
                if (Boolean.TRUE.equals(bool(d, "fromMe")) && "live".equals(Json.str(d, "source")) && kind == Notable.CONTENT) live.read(chat);
                if (w != null) w.live(open ? w.pane.jid : listed);
                if (from != null && !looking) live.notice(listed, from, text, notice);
            });
        };
    }

    public void read(String jid) {
        // only the count: a "marked as unread" is lifted by choosing the chat, or by the phone
        count(() -> ChatStates.seen(hub.index.db(), hub.account, jid));
    }

    private void count(Runnable write) {
        counts.execute(() -> {
            try {
                write.run();
            } catch (RuntimeException e) {
                chatsgate.whatsappfx.core.Log.warn("unread count not written: " + e.getMessage());
            }
        });
    }

    /** A call's state changed: its row in an open chat is redrawn (ringing, then missed or answered with its length). */
    public static void callChanged(Hub hub, String chat) {
        if (chat == null) return;
        Platform.runLater(() -> { var w = ChatWindow.current(hub); if (w != null) w.live(chat); });
    }

    /**
     * FX thread. The messages of the few seconds after the first are gathered into one notice: one message shows its
     * sender and text and opens its chat; several name their senders and open the chats.
     */
    private void notice(String chat, String from, String text, Notice show) {
        noticeFrom.add(from);
        noticeChats.add(chat);
        noticeCount++;
        noticeText = from + ": " + text;
        if (noticeDue) return;
        noticeDue = true;
        CompletableFuture.delayedExecutor(NOTICE_GAP_MS, TimeUnit.MILLISECONDS).execute(() -> Platform.runLater(() -> {
            noticeDue = false;
            if (noticeCount == 0) return;
            if (noticeCount == 1) show.show("New WhatsApp message", noticeText, chat);
            else show.show(noticeCount + " new WhatsApp messages", "From " + String.join(", ", noticeFrom),
                    noticeChats.size() == 1 ? noticeChats.iterator().next() : null);
            noticeFrom.clear();
            noticeChats.clear();
            noticeCount = 0;
        }));
    }

    static String preview(JsonObject d) {
        var text = Json.str(d, "text");
        if (text == null || text.isBlank()) {
            var media = d.has("media") && d.get("media").isJsonObject() ? Json.str(d.getAsJsonObject("media"), "kind") : null;
            text = media != null ? "📎 " + media : Json.str(d, "mediaType") != null ? "📎 " + Json.str(d, "mediaType") : "(message)";
        }
        text = text.replace('\n', ' ');
        return text.length() > 160 ? text.substring(0, 160) + "…" : text;
    }

    private static Boolean bool(JsonObject d, String k) {
        return d.has(k) && d.get(k).isJsonPrimitive() ? d.get(k).getAsBoolean() : null;
    }

    private static long num(JsonObject d, String k) {
        return d.has(k) && d.get(k).isJsonPrimitive() ? d.get(k).getAsLong() : 0;
    }
}
