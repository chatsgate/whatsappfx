package chatsgate.whatsappfx.daemon.memory;

import chatsgate.whatsappfx.core.Log;

import javax.management.NotificationEmitter;
import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryNotificationInfo;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Writes down what fills the memory just before it runs out: how many objects of which class, never what is in them. An app that ran out
 * can no longer say why, and a heap dump would carry the messages of its owner (PRP 001H).
 */
public final class HeapWatch {

    /** Share of the most the heap may grow to that is still in use after a collection. */
    static final double NEARLY_FULL = 0.8;
    static final int KEEP = 3, CLASSES = 80;
    static final long PAUSE_NANOS = 10 * 60 * 1_000_000_000L;

    /** Lines the app adds to the file, such as how many pictures it holds: counts only, never content. */
    public static final List<Supplier<String>> FACTS = new CopyOnWriteArrayList<>();

    private final Path dir;
    private final Runnable then;
    private final AtomicLong last = new AtomicLong(System.nanoTime() - PAUSE_NANOS);

    HeapWatch(Path dir, Runnable then) {
        this.dir = dir;
        this.then = then;
    }

    /** {@code dir} gets the files; the caches are let go afterwards, which may be enough to go on. */
    public static void start(Path dir) {
        new HeapWatch(dir, () -> FreeMemory.now("nearly all memory is in use")).listen();
    }

    void listen() {
        var max = Runtime.getRuntime().maxMemory();
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.isCollectionUsageThresholdSupported() && pool.getName().contains("Old")) {
                pool.setCollectionUsageThreshold((long) (max * NEARLY_FULL));
            }
        }
        ((NotificationEmitter) ManagementFactory.getMemoryMXBean()).addNotificationListener((n, _) -> {
            if (n.getType().equals(MemoryNotificationInfo.MEMORY_COLLECTION_THRESHOLD_EXCEEDED)) nearlyFull();
        }, null, null);
    }

    private void nearlyFull() {
        var before = last.get();
        var now = System.nanoTime();
        if (now - before < PAUSE_NANOS || !last.compareAndSet(before, now)) return;
        // not on the JVM's notification thread: the count takes a full collection
        Thread.ofPlatform().daemon().name("wa-heap-watch").start(() -> {
            try {
                Log.warn("nearly all memory is in use; what fills it is written to " + write());
                then.run();
            } catch (Throwable e) {
                Log.warn("memory nearly full, not written down: " + e);
            }
        });
    }

    Path write() throws Exception {
        var table = (String) ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"),
                "gcClassHistogram", new Object[]{new String[0]}, new String[]{String[].class.getName()});
        Files.createDirectories(dir);
        var file = dir.resolve("memory-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".txt");
        var facts = FACTS.stream().map(f -> f.get() + "\n").collect(Collectors.joining());
        Files.writeString(file, Reading.now() + "\n" + facts + table.lines().limit(CLASSES).collect(Collectors.joining("\n")) + "\n");
        try (var s = Files.list(dir)) {
            for (var old : s.filter(p -> p.getFileName().toString().startsWith("memory-")).sorted(Comparator.reverseOrder()).skip(KEEP).toList()) Files.delete(old);
        }
        return file;
    }
}
