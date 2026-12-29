package chatsgate.whatsappfx.daemon.memory;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.LiveCalls;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Gives memory back: asks the caches to let go, collects, and on Windows pages the working set out. Done when a person asks, and by
 * {@link #keepIdleSmall} while no window shows: WhatsApp traffic keeps the app "busy" all day, so a trim that waits for quiet never
 * comes again once messages have pulled the pages back in (PRP 001H).
 */
public final class FreeMemory {

    /** With no window shown and this much in RAM, the app gives memory back. */
    static final long TOO_MUCH_MB = 120;
    static final int CHECK_MINUTES = 5, AFTER_WINDOWS_SECONDS = 3;
    private static final AtomicBoolean WAITING = new AtomicBoolean();

    /** Each drops something that can be made again; run before the collection. */
    public static final List<Runnable> CACHES = new CopyOnWriteArrayList<>();

    private FreeMemory() {}

    public static synchronized Freed now(String why) {
        var before = Reading.now();
        for (var c : CACHES) {
            try { c.run(); } catch (Exception e) { Log.warn("cache not released: " + e.getMessage()); }
        }
        System.gc();
        settle(); // G1 hands the freed heap back to Windows a moment after the collection, not during it
        var collected = Reading.now();
        var did = ProcessMemory.trimWorkingSet();
        var freed = new Freed(before, collected, Reading.now(), did);
        Log.info("memory freed (" + why + "): " + freed.map().entrySet().stream().filter(e -> !e.getKey().equals("summary")).toList());
        return freed;
    }

    /**
     * The chats windows were just closed or minimised: one collection a few seconds later, if they still are. G1 hands heap back only at a
     * collection, and an app nobody works in makes so little garbage that none comes: it kept 150 MB where 80 to 100 do (PRP 002S).
     */
    public static void afterWindows(BooleanSupplier stillGone) {
        if (WAITING.getAndSet(true)) return;
        CompletableFuture.delayedExecutor(AFTER_WINDOWS_SECONDS, TimeUnit.SECONDS).execute(() -> {
            WAITING.set(false);
            if (stillGone.getAsBoolean() && !LiveCalls.any()) System.gc();
        });
    }

    private static void settle() {
        try { Thread.sleep(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** {@code windowShowing} says whether a person is looking; a live call is never disturbed by a collection. */
    public static void keepIdleSmall(BooleanSupplier windowShowing) {
        Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("wa-memory").factory()).scheduleWithFixedDelay(() -> {
            try {
                var ws = Reading.now().workingSet();
                if (ws > TOO_MUCH_MB && !LiveCalls.any() && !windowShowing.getAsBoolean()) now("no window open, " + ws + " MB in RAM");
            } catch (Exception e) {
                Log.warn("memory check: " + e.getMessage());
            }
        }, CHECK_MINUTES, CHECK_MINUTES, TimeUnit.MINUTES);
    }
}
