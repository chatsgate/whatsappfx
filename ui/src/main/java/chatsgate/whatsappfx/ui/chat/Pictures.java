package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.application.Platform;
import javafx.scene.image.Image;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Profile pictures and group icons for the chat window. Asked for lazily, by the avatars that are on screen: the file cache under the
 * account's {@code avatars} folder answers at once, and the connector's {@code profile.picture} is asked in the background, one at a time,
 * to fetch a missing picture or to notice that it changed (the connector passes the id of the cached one, so an unchanged picture costs
 * a tiny query and no download). Nothing here runs on the FX thread except the callbacks.
 */
final class Pictures {

    /** A transient failure (connector down, timeout) is retried after this long; "no picture" is remembered by the connector for a day. */
    private static final long RETRY_MS = 5 * 60_000;
    /** A cached picture is checked for change at most this often per run. */
    private static final long RECHECK_MS = 60 * 60_000;
    /** Decoded pictures kept, about 128 of them: many more than are on screen. One let go is read from its file when it is drawn again. */
    private static final long KEEP_BYTES = 8L << 20;

    private final Hub hub;
    private final File dir;
    /** Asks the connector, one at a time: it spaces its requests anyway, and this keeps the window's own reads (ChatData.io) free. The
     * chat asked about last goes first, ahead of those queued while scrolling past. */
    final ExecutorService worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new LinkedBlockingDeque<>() {
        @Override public boolean offer(Runnable r) { return offerFirst(r); }
    }, Thread.ofVirtual().name("wa-pictures").factory());
    /** Reads the saved files, apart from the asking: a picture already on disk never waits for the network. */
    private final ExecutorService disk = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("wa-pictures-disk").factory());

    // all of these are touched on the FX thread only, except where noted
    final Kept<Image> images = new Kept<>(KEEP_BYTES, i -> (long) (i.getWidth() * i.getHeight() * 4));
    private final Set<String> noPicture = new HashSet<>();
    final Map<String, Long> checked = new HashMap<>();
    private final Map<String, Long> failedAt = new HashMap<>();
    /** Who is waiting for WhatsApp's answer about a chat. */
    private final Map<String, List<Consumer<Image>>> waiting = new HashMap<>();
    /** Who is waiting for a chat's saved file, so that a row drawn again does not have it read again. */
    private final Map<String, List<Consumer<Image>>> reading = new HashMap<>();
    /** Chats found without a saved file, until WhatsApp's answer brings one. */
    private final Set<String> noFile = new HashSet<>();

    Pictures(Hub hub) {
        this.hub = hub;
        this.dir = Paths2.account(hub.account).resolve("avatars").toFile();
    }

    /**
     * Calls {@code then} on the FX thread with the picture, now if it is already in memory and later when it arrives; never with null
     * (a chat without a picture keeps its initials or silhouette). Call from the FX thread.
     */
    void load(String jid, Consumer<Image> then) {
        if (jid == null || jid.equals("status@broadcast")) return;
        var have = images.get(jid);
        if (have != null) then.accept(have);
        var now = System.currentTimeMillis();
        try {
            // whether or not WhatsApp is being asked: a saved picture that is not in memory is read, also while the answer is still waited for
            if (have == null && !noPicture.contains(jid) && !noFile.contains(jid)) readSaved(jid, then);
            if (now - checked.getOrDefault(jid, 0L) < RECHECK_MS || now - failedAt.getOrDefault(jid, 0L) < RETRY_MS) return;
            var list = waiting.get(jid);
            if (list != null) { list.add(then); return; }
            waiting.put(jid, new ArrayList<>(List.of(then)));
            worker.submit(() -> fetch(jid));
        } catch (RejectedExecutionException closed) {
            waiting.remove(jid);
        }
    }

    private void readSaved(String jid, Consumer<Image> then) {
        var list = reading.get(jid);
        if (list != null) { list.add(then); return; }
        reading.put(jid, new ArrayList<>(List.of(then)));
        disk.submit(() -> {
            var saved = cachedFile(jid);
            var img = saved == null ? null : read(saved);
            Platform.runLater(() -> {
                var wanting = reading.remove(jid);
                if (img == null) { noFile.add(jid); return; }
                if (wanting == null || noPicture.contains(jid)) return; // closed, or removed on the phone while the file was being read
                if (images.get(jid) == null) images.put(jid, img); // one WhatsApp just brought is newer
                var newest = images.get(jid);
                wanting.forEach(c -> c.accept(newest));
            });
        });
    }

    /** The window closed: what was still to be asked for is dropped (each request holds the avatars waiting for it, and with them the window). FX thread. */
    void close() {
        worker.shutdownNow();
        disk.shutdownNow();
        waiting.clear();
        reading.clear();
        images.clear();
    }

    private void fetch(String jid) {
        Image img = null;
        var none = false;
        var failed = false;
        try {
            var cached = cachedFile(jid);
            if (hub.connector.alive()) {
                var reply = hub.connector.call("profile.picture", Map.of("jid", jid), 60);
                if (reply.get("ok").getAsBoolean()) {
                    var res = reply.getAsJsonObject("result");
                    var path = res.has("path") ? res.get("path").getAsString() : "";
                    if (path.isEmpty()) none = true;
                    else if (cached == null || !new File(path).equals(cached)) img = read(new File(path)); // unchanged: what is on screen stays
                } else {
                    failed = true;
                }
            } else {
                failed = cached == null;
            }
        } catch (Exception e) {
            failed = true;
        }
        var fImg = img;
        var fNone = none;
        var fFailed = failed;
        Platform.runLater(() -> {
            var now = System.currentTimeMillis();
            if (fFailed) failedAt.put(jid, now);
            else {
                checked.put(jid, now);
                if (fNone) { noPicture.add(jid); images.remove(jid); }
                else { noPicture.remove(jid); noFile.remove(jid); }
            }
            if (fImg != null) images.put(jid, fImg);
            var list = waiting.remove(jid);
            if (list != null && fImg != null) list.forEach(c -> c.accept(fImg));
            // a picture removed on the phone: the avatars showing it go back to initials or silhouette on their next set()
        });
    }

    /** The newest file for this chat in the avatars folder, or null. Mirrors the connector's naming: {@code <jid>.<pictureId>.jpg}. */
    private File cachedFile(String jid) {
        var base = name(jid) + ".";
        var files = dir.listFiles((d, n) -> n.startsWith(base) && n.endsWith(".jpg"));
        if (files == null || files.length == 0) return null;
        File best = files[0];
        for (var f : files) if (f.lastModified() > best.lastModified()) best = f;
        return best;
    }

    private static Image read(File f) {
        var img = new Image(f.toURI().toString(), 128, 128, true, true, false);
        return img.isError() || img.getWidth() <= 0 ? null : img;
    }

    static String name(String jid) {
        return jid.replace(':', '_').replace('/', '_').replace((char) 92, '_').replace('@', '_');
    }
}
