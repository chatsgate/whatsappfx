package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Connector;
import chatsgate.whatsappfx.core.Log;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Asks one number's connector every minute whether it answers, and acts when it does not (PRP 002A). Before, a connector that had
 * stopped answering stayed "online" for hours and nothing recovered until the app was restarted.
 *
 * <p>Two asks in a row without an answer: the number is marked offline and its connector restarted, and the number's trouble line says so.
 * An event handled for over a minute is something else: the connector is not at fault, so it is not restarted; the trouble line says the
 * app is stuck, and wa.log gets where the handler waits.
 */
final class ConnectorHealth {

    static final long EVERY_S = 60, ANSWER_S = 20, STALL_S = 60;
    static final int MISSES = 2;

    private static final ScheduledExecutorService TICKS =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("wa-connector-health").factory());

    private final Connector connector;
    private final Consumer<String> trouble;
    private final Runnable offline;
    private final long answerS, stallS;
    private int misses;
    private boolean stallLogged, started;
    private volatile String now;

    /** {@code trouble} is told the sentence for the number (null when all is well again); {@code offline} marks it not connected. */
    ConnectorHealth(Connector connector, Consumer<String> trouble, Runnable offline, long answerS, long stallS) {
        this.connector = connector;
        this.trouble = trouble;
        this.offline = offline;
        this.answerS = answerS;
        this.stallS = stallS;
    }

    synchronized void start() {
        if (started) return;
        started = true;
        TICKS.scheduleWithFixedDelay(this::tick, EVERY_S, EVERY_S, TimeUnit.SECONDS);
    }

    /** What is wrong now, in words for a person, or null. */
    String trouble() { return now; }

    void tick() {
        try {
            check();
        } catch (Throwable t) {
            Log.error("connector health check failed", t);
        }
    }

    void check() {
        if (!connector.alive()) return; // its exit is handled where it is noticed: a restart
        var stalled = connector.events.stalledSeconds();
        if (stalled >= stallS) {
            stuck(stalled);
            return;
        }
        stallLogged = false;
        try {
            connector.call("ping", null, answerS);
            misses = 0;
            say(null);
        } catch (IOException e) {
            if (!connector.alive() || ++misses < MISSES) return;
            misses = 0;
            Log.warn("the connector did not answer " + MISSES + " asks in a row (" + e.getMessage() + ", " + connector.unanswered()
                    + " request(s) unanswered, last line " + connector.quietSeconds() + " s ago): marking the number offline and restarting it");
            say("The connection to WhatsApp stopped answering, so WhatsappFx is restarting it. Messages wait on WhatsApp's side until it is back.");
            offline.run();
            connector.kill();
        }
    }

    private void stuck(long seconds) {
        var ev = connector.events;
        if (!stallLogged) {
            stallLogged = true;
            var where = Arrays.stream(ev.stack()).limit(12).map(String::valueOf).collect(Collectors.joining(" < "));
            Log.warn("event '" + ev.busyWith() + "' has been handled for " + seconds + " s, " + ev.waiting() + " more waiting; the handler is at: " + where);
        }
        say("WhatsappFx has been stuck for " + Math.max(1, seconds / 60) + " min on one incoming update, so new messages are not being saved. Quit and start WhatsappFx again; wa.log says where it is stuck.");
    }

    private void say(String s) {
        if (java.util.Objects.equals(s, now)) return;
        now = s;
        trouble.accept(s);
    }
}
