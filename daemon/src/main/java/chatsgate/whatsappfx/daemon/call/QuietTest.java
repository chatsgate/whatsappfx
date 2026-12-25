package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.daemon.Accounts;
import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

/**
 * The quiet test (PRP 002Q): while it is on, calls and messages between the numbers linked in this app make no sound, take no
 * microphone and open no window or card, so they can be tried while a person works at the PC. Everything with anyone else is as
 * always. Off by default; it ends by itself ({@code quietTestUntil} in the settings).
 */
public final class QuietTest {

    public static final String FLAG = "--quiet-test";
    public static final int DEFAULT_HOURS = 4, MAX_HOURS = 12;

    /** Numbers seen linked during this run: a connector that restarts has no number for a moment, and must not ring in it. */
    static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    private QuietTest() {}

    public static boolean on(Hub hub) { return hub.config.quietTest(); }

    /** Whether this address ({@code user@server}, a phone number or a LID) is one of the app's own and the quiet test is on. */
    public static boolean covers(Hub hub, String peer) { return on(hub) && own(hub.accounts).test(peer); }

    static Predicate<String> own(Accounts accounts) {
        return own(() -> accounts.all().stream().flatMap(h -> h.ownIds().stream()).toList(), SEEN);
    }

    static Predicate<String> own(Supplier<? extends Collection<String>> ids, Set<String> seen) {
        return peer -> {
            ids.get().stream().map(OwnNumbers::key).filter(Objects::nonNull).forEach(seen::add);
            var k = OwnNumbers.key(peer);
            return k != null && seen.contains(k);
        };
    }

    /** The hours a start with {@code --quiet-test[=hours]} asks for; 0 when it does not. */
    public static int hours(List<String> args) {
        for (var a : args) {
            if (a.equals(FLAG)) return DEFAULT_HOURS;
            if (!a.startsWith(FLAG + "=")) continue;
            try {
                return Math.clamp(Integer.parseInt(a.substring(FLAG.length() + 1)), 0, MAX_HOURS);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }
}
