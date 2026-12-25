package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.store.linked.protobuf.StoreCipher;
import com.github.auties00.cobalt.store.linked.protobuf.persistent.WhatsmeowMove;
import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SessionBridge;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * Hands the linked device of one number from the Go connector to this one, or back, without linking again. Neither may run.
 * Both are named by the same {@code --store} the app gives them. A move that was interrupted is finished by the same command.
 */
public final class Move {
    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !List.of("to-cobalt", "to-go").contains(args[0])) {
            System.err.println("usage: to-cobalt|to-go <session-bridge program> <the connector's --store>; the store's key in WHATSAPPFX_DB_KEY");
            System.exit(2);
        }
        try {
            System.out.println(run(args[0].equals("to-cobalt"), Path.of(args[1]), Path.of(args[2]), System.getenv("WHATSAPPFX_DB_KEY")));
        } catch (IOException | RuntimeException refused) {
            System.err.println("not moved: " + refused.getMessage());
            System.exit(1);
        }
    }

    /** Whether this number's login is with Cobalt. {@code store} is the connector's --store. */
    public static boolean isHere(Path store) { return Files.exists(Session.idFile(Session.folder(store.toString()))); }

    /** To the connector in Go, which must be installed after this; {@code bridge} is the fork's tools/session-bridge. */
    public static void back(Path bridge, Path store, String key) throws IOException { run(false, bridge, store, key); }

    static String run(boolean toCobalt, Path bridge, Path store, String key) throws IOException {
        var plain = key == null || key.isBlank();
        var go = plain ? store : store.toAbsolutePath().resolveSibling("whatsmeow.enc.db"); // storekey.go
        var folder = Session.folder(store.toString());
        var idFile = Session.idFile(folder);
        var move = new WhatsmeowMove(new SessionBridge(bridge, plain ? null : key), folder, plain ? StoreCipher.NONE : StoreCipher.of(HexFormat.of().parseHex(key)));
        if (toCobalt) {
            Files.createDirectories(folder);
            FirstMove.keep(idFile, move.toCobalt(go).toString());
            return "the session is with Cobalt now";
        }
        if (!Files.exists(idFile)) throw new IOException("Cobalt has no session here: " + folder);
        move.toWhatsmeow(UUID.fromString(Files.readString(idFile).strip()), go);
        Files.delete(idFile); // last, so that an interrupted move finds it again; Cobalt refuses the session by itself meanwhile
        return "the session is with the Go connector now";
    }
}
