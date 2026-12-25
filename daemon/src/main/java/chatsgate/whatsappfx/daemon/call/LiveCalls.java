package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import module java.base;

/**
 * The calls in progress on this PC, of every number, and the work a call leaves when it ends (its recording written, made compact
 * and filed, its transcript saved). What stops the app asks here first (PRP 0013): it refuses while a call is live unless forced, and
 * a forced or system stop hangs the calls up and waits for that work, so a quit never again cuts a call and loses its transcript.
 */
public final class LiveCalls {

    private record Live(String account, String contact, CallSession session) {}

    static final Map<CallSession, Live> LIVE = new ConcurrentHashMap<>();
    static final AtomicInteger FINISHING = new AtomicInteger();

    private LiveCalls() {}

    /** A call answered or placed here; it leaves the list when it ends. */
    public static void started(String account, String contact, CallSession s) {
        LIVE.put(s, new Live(account, contact, s));
        s.onChange(x -> { if (!x.phase().live()) LIVE.remove(x); });
        if (!s.phase().live()) LIVE.remove(s);
    }

    public static boolean any() {
        LIVE.keySet().removeIf(s -> !s.phase().live());
        return !LIVE.isEmpty();
    }

    /** "a call with Asha (default)", one per live call. */
    public static List<String> describe() {
        return LIVE.values().stream().filter(l -> l.session().phase().live()).map(l -> "a call with " + l.contact() + " (" + l.account() + ")").toList();
    }

    /** Another microphone (or speaker) was chosen: every live call moves to it. */
    public static void deviceChosen(boolean microphone) {
        for (var s : LIVE.keySet()) Thread.ofVirtual().name("call-device-" + s.callId()).start(() -> s.deviceChosen(microphone));
    }

    /** What a refused stop says, or null when nothing is live. */
    public static String refusal(String what) {
        if (!any()) return null;
        return what + " refused: " + String.join(", ", describe()) + " is in progress, and stopping now would cut it. Hang up first, or force it"
                + " (whatsappcli quit --force): the call is then ended cleanly, its recording filed and its transcript saved, before WhatsappFx stops.";
    }

    /**
     * Work a call leaves that must be done before the process ends. Returns what to run when it is done; running it twice counts
     * once, so a {@code finally} and an early return may both call it.
     */
    public static Runnable finishing(String what) {
        FINISHING.incrementAndGet();
        var done = new AtomicBoolean();
        return () -> { if (done.compareAndSet(false, true) && FINISHING.decrementAndGet() == 0) Log.info("call work done: " + what); };
    }

    public static int unfinished() { return FINISHING.get(); }

    /** Hangs up every live call; returns how many. */
    public static int hangUpAll() {
        var n = 0;
        for (var l : List.copyOf(LIVE.values())) {
            if (!l.session().phase().live()) continue;
            Log.info("ending the call with " + l.contact() + " (" + l.account() + ") before stopping");
            try {
                l.session().hangup();
                n++;
            } catch (RuntimeException e) {
                Log.warn("call not hung up cleanly: " + e);
            }
        }
        return n;
    }

    /** Waits until no call is live and its work is done, at most {@code max}; true when everything finished. */
    public static boolean awaitFinished(Duration max) {
        var until = System.nanoTime() + max.toNanos();
        while (System.nanoTime() < until) {
            if (!any() && FINISHING.get() <= 0) return true;
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        Log.warn("stopping with call work unfinished: " + String.join(", ", describe()) + (FINISHING.get() > 0 ? " (" + FINISHING.get() + " step(s) still running)" : ""));
        return false;
    }

    /** Ends what is live and waits for its work: before a forced quit, and from the system's shutdown. */
    public static boolean endAndFinish(Duration max) {
        if (hangUpAll() > 0 || FINISHING.get() > 0) Log.info("waiting up to " + max.toSeconds() + " s for calls to be filed and transcripts saved");
        return awaitFinished(max);
    }
}
