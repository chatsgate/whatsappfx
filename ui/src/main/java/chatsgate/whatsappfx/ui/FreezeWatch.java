package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.wire.Paths2;
import javafx.application.Platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Notices when the window thread stops answering and writes down what every thread was doing (stacks only, no message content),
 * so the next "it hung" has evidence (PRP 001H). One small ping every five seconds.
 */
final class FreezeWatch {

    static final int EVERY_S = 5, KEEP = 3, MISSES = 2;

    private final Executor ui;
    private final Path dir;
    private final Consumer<Path> onFreeze;
    private final AtomicBoolean pending = new AtomicBoolean();
    private int misses;

    FreezeWatch(Executor ui, Path dir, Consumer<Path> onFreeze) {
        this.ui = ui;
        this.dir = dir;
        this.onFreeze = onFreeze;
    }

    static void start(Consumer<Path> onFreeze) {
        var watch = new FreezeWatch(Platform::runLater, Paths2.home().resolve("run"), onFreeze);
        Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("wa-freeze-watch").factory())
                .scheduleWithFixedDelay(watch::tick, EVERY_S, EVERY_S, TimeUnit.SECONDS);
    }

    /** One ping. A ping still unanswered {@link #MISSES} ticks later is a freeze, written down once until it answers again. */
    void tick() {
        if (pending.compareAndSet(false, true)) {
            misses = 0;
            chatsgate.whatsappfx.daemon.WindowStuck.answering();
            ui.execute(() -> pending.set(false));
        } else if (++misses == MISSES) {
            chatsgate.whatsappfx.daemon.WindowStuck.since(System.currentTimeMillis() - EVERY_S * MISSES * 1000L);
            try {
                var file = dump();
                Log.warn("the window thread has not answered for " + EVERY_S * MISSES + " s; threads written to " + file);
                onFreeze.accept(file);
            } catch (Exception e) {
                Log.warn("freeze not written down: " + e.getMessage());
            }
        }
    }

    Path dump() throws IOException {
        Files.createDirectories(dir);
        var out = new StringBuilder();
        Thread.getAllStackTraces().forEach((t, stack) -> {
            out.append('"').append(t.getName()).append("\" ").append(t.getState()).append('\n');
            for (var f : stack) out.append("    at ").append(f).append('\n');
        });
        var file = dir.resolve("freeze-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
        Files.writeString(file, out);
        try (var s = Files.list(dir)) {
            for (var old : s.filter(p -> p.getFileName().toString().startsWith("freeze-")).sorted(Comparator.reverseOrder()).skip(KEEP).toList()) Files.delete(old);
        }
        return file;
    }
}
