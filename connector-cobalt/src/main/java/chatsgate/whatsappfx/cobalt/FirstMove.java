package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.store.linked.protobuf.StoreCipher;
import com.github.auties00.cobalt.store.linked.protobuf.persistent.WhatsmeowMove;
import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SessionBridge;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/**
 * Up to 0.3.16 the login of a number was kept by a connector in Go. The first start after that takes it over, once, without linking again.
 * Nothing of the old login is changed: its file only gets another name (.at-cobalt) after the new one is complete. A start that was cut off in the
 * middle is finished by the next one. When it cannot be done, the number is as if not linked, the person is told why, and the next start tries again.
 */
final class FirstMove {
    private static final long IN_USE_MS = Long.getLong("wfx.move.wait", 30_000), SPARE = Long.getLong("wfx.move.spare", 64L << 20);

    private FirstMove() {}

    /** Said to the person, so whole sentences. */
    static final class Failed extends Exception {
        Failed(String words, Throwable cause) { super(words, cause); }
    }

    /** The number's login is with Cobalt when this returns, or there is none. One number after the other: a large login needs memory. */
    static void ensure(Path store, String key, Out out) throws Failed {
        var folder = Session.folder(store.toString());
        var idFile = Session.idFile(folder);
        if (Files.exists(idFile)) return;
        synchronized (FirstMove.class) {
            var old = old(store, key);
            if (old == null) return;
            var bridge = new SessionBridge(null, old.key());
            var move = new WhatsmeowMove(bridge, folder, key == null ? StoreCipher.NONE : StoreCipher.of(HexFormat.of().parseHex(key)));
            var begin = System.nanoTime();
            for (var end = begin + IN_USE_MS * 1_000_000; ; ) {
                try {
                    if (!Files.exists(aside(old.file())) && bridge.probe(old.file()) == 0) return; // it was never linked, or no longer
                    out.event("moving", null);
                    room(old.file(), folder);
                    Files.createDirectories(folder);
                    var id = move.toCobalt(old.file());
                    keep(idFile, id.toString());
                    out.note("the login was taken over from the earlier connector in " + (System.nanoTime() - begin) / 1_000_000 + " ms");
                    return;
                } catch (IOException | RuntimeException error) {
                    if (String.valueOf(error.getMessage()).contains("in use") && System.nanoTime() < end) { // the earlier version is just ending
                        pause();
                        continue;
                    }
                    out.note("the login was not taken over: " + error);
                    throw new Failed(words(error), error);
                }
            }
        }
    }

    /** The old login's file and its key; one from before 0.2 may still be a plain file. */
    private record Old(Path file, String key) {}

    private static Old old(Path store, String key) {
        var plain = store.toAbsolutePath();
        if (key != null) {
            var encrypted = plain.resolveSibling("whatsmeow.enc.db");
            if (Files.exists(encrypted) || Files.exists(aside(encrypted))) return new Old(encrypted, key);
        }
        return Files.exists(plain) || Files.exists(aside(plain)) ? new Old(plain, null) : null;
    }

    static Path aside(Path file) { return file.resolveSibling(file.getFileName() + ".at-cobalt"); }

    /** The link is over: the copy that was kept of it must never be taken for a login again. */
    static void retire(Path store) throws IOException {
        for (var file : List.of(store.toAbsolutePath(), store.toAbsolutePath().resolveSibling("whatsmeow.enc.db"))) {
            if (!Files.exists(aside(file))) continue;
            var name = file.resolveSibling(file.getFileName() + ".out-of-date");
            Files.move(aside(file), name, StandardCopyOption.REPLACE_EXISTING);
            SessionBridge.setLogAside(aside(file), name);
        }
    }

    private static void room(Path file, Path folder) throws IOException {
        if (!Files.exists(file)) return;
        var log = file.resolveSibling(file.getFileName() + "-wal");
        var needed = 2 * (Files.size(file) + (Files.exists(log) ? Files.size(log) : 0)) + SPARE;
        if (Files.getFileStore(folder.toAbsolutePath().getParent()).getUsableSpace() < needed) throw new FileSystemException(null, null, "There is not enough space on the disk");
    }

    /** Whole or not at all: an empty file here would lose the login. */
    static void keep(Path file, String text) throws IOException {
        var part = file.resolveSibling(file.getFileName() + ".part");
        try (var out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            out.write(ByteBuffer.wrap(text.getBytes()));
            out.force(true);
        }
        com.github.auties00.cobalt.util.FileMoves.move(part, file, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void pause() throws Failed {
        try {
            Thread.sleep(500);
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
            throw new Failed("WhatsappFx was stopped while it took over this number's login.", stop);
        }
    }

    private static final String EITHER_WAY = " Your chats and the old login are untouched.";

    static String words(Throwable error) {
        var text = String.valueOf(error.getMessage());
        if (text.contains("in use")) return "Another program still has this number's login open, probably the earlier WhatsappFx. Quit it, or restart the computer, and start WhatsappFx again." + EITHER_WAY;
        if (text.contains("key does not open")) return "This number's login is locked with a key that is not on this computer any more. Put the key back with its recovery code (whatsappcli key --restore <code> --replace) and start WhatsappFx again, "
                + "or link this number again with your phone." + EITHER_WAY;
        if (text.toLowerCase(Locale.ROOT).matches("(?s).*(not enough space|no space left|disk full).*")) return "The disk is full, so this number's login could not be taken over into the new version. Free some space and start WhatsappFx again." + EITHER_WAY;
        return "This number's login could not be taken over into the new version (" + text + "). Start WhatsappFx again to try once more, or link this number again with your phone." + EITHER_WAY;
    }
}
