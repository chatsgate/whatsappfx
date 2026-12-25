package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.Paths2;

import module java.base;

/**
 * The connector in Java (connector-cobalt, an experiment) in place of the one in Go, for the numbers whose session was moved to it.
 * Nothing chooses it but the session itself: its {@code Move} leaves the session with exactly one of the two, and this looks which.
 * It is not part of any release; it is installed by hand in {@code bin/cobalt}, with a file {@code args} for the java launcher.
 */
public final class CobaltConnector {

    private CobaltConnector() {}

    /** Whether this number's session is with the Java connector: then the Go one must not start on it. */
    public static boolean has(String accountId) {
        return Files.isRegularFile(Path.of(Paths2.sessionDb(accountId) + ".cobalt", "account-id.txt"));
    }

    static Path args() { return Paths2.home().resolve("bin").resolve("cobalt").resolve("args"); }

    /** The start of its command; the connector's own arguments follow. */
    static List<String> launch() {
        if (!Files.isRegularFile(args())) throw new IllegalStateException("this number's session is with the Java connector, which is not installed: " + args());
        return List.of("java", "@" + args());
    }

    /** Whether a command begins with {@link #launch()}. */
    static boolean launches(List<String> command) {
        return command.size() > 2 && command.get(0).equals("java") && command.get(1).equals("@" + args());
    }
}
