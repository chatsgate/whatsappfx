package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.Paths2;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The append-only truth. One NDJSON file per chat, one message per line, in arrival order.
 *
 * <p>The index is a rebuildable view over this, never the other way round: a corrupted database is
 * then a re-index rather than a data loss, and the file is greppable without any of our code.
 * Appends return the byte offset they wrote at, which is how the index gets a message body back
 * without storing it twice.
 */
public final class Journal {

    private final Path dir;
    private final Map<String, Long> sizes = new HashMap<>();

    public Journal(String accountId) {
        this.dir = Paths2.journalDir(accountId);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("cannot create journal at " + dir, e);
        }
    }

    public Path fileFor(String chatJid) {
        return dir.resolve(Slug.userPart(chatJid) + "-" + Slug.shortHash(chatJid) + ".ndjson");
    }

    /** Appends one line and returns the offset it starts at. */
    public synchronized long append(String chatJid, String jsonLine) throws IOException {
        return appendAll(chatJid, List.of(jsonLine)).getFirst();
    }

    /** Several lines of one chat in one write, and the offset each starts at: an import files a chat at a time. */
    public synchronized List<Long> appendAll(String chatJid, List<String> jsonLines) throws IOException {
        var f = fileFor(chatJid);
        var at = sizes.computeIfAbsent(f.toString(), k -> {
            try {
                return Files.exists(f) ? Files.size(f) : 0L;
            } catch (IOException e) {
                return 0L;
            }
        });
        var out = new ByteArrayOutputStream();
        var offsets = new ArrayList<Long>(jsonLines.size());
        for (var line : jsonLines) {
            var bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
            offsets.add(at + out.size());
            out.write(bytes);
        }
        Files.write(f, out.toByteArray(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        sizes.put(f.toString(), at + out.size());
        return offsets;
    }

    /** Reads back one line by the offset {@link #append} returned. */
    public String lineAt(String chatJid, long offset) throws IOException {
        var f = fileFor(chatJid);
        if (!Files.exists(f)) return null;
        try (var ch = FileChannel.open(f, StandardOpenOption.READ)) {
            return readLine(ch, offset);
        }
    }

    /** Several lines of one chat by their offsets, the file opened once; an offset past the end is left out. */
    public Map<Long, String> linesAt(String chatJid, Collection<Long> offsets) throws IOException {
        var out = new HashMap<Long, String>();
        var f = fileFor(chatJid);
        if (offsets.isEmpty() || !Files.exists(f)) return out;
        try (var ch = FileChannel.open(f, StandardOpenOption.READ)) {
            for (var at : new TreeSet<>(offsets)) {
                var line = readLine(ch, at);
                if (line != null) out.put(at, line);
            }
        }
        return out;
    }

    /** In 8 KB reads (a line with a thumbnail is tens of KB, which a byte-at-a-time read made slow). */
    static String readLine(FileChannel ch, long at) throws IOException {
        var buf = ByteBuffer.allocate(8192);
        var bytes = new ByteArrayOutputStream();
        for (var pos = at; ; ) {
            buf.clear();
            var n = ch.read(buf, pos);
            if (n <= 0) break;
            var arr = buf.array();
            for (var i = 0; i < n; i++) {
                if (arr[i] == '\n') {
                    bytes.write(arr, 0, i);
                    return text(bytes);
                }
            }
            bytes.write(arr, 0, n);
            pos += n;
        }
        return bytes.size() == 0 ? null : text(bytes);
    }

    private static String text(ByteArrayOutputStream bytes) {
        var s = bytes.toString(StandardCharsets.UTF_8);
        return s.endsWith("\r") ? s.substring(0, s.length() - 1) : s;
    }

    public Path dir() {
        return dir;
    }
}
