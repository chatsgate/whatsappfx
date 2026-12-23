package chatsgate.whatsappfx.ui;

import javafx.application.Platform;
import littlejlib.vertbar.VertBar;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;

import module java.base;

/**
 * Counts what is still held of windows that were closed (PRP 001H). Windows are opened for real, so these tests run only on JavaFX's
 * headless platform and are skipped elsewhere: {@code mvn -Pheadless -pl ui -am test -Dtest=*LeakTest -Dsurefire.failIfNoSpecifiedTests=false}.
 * With {@code -Dleak.dump=<file.hprof>} the heap of the test is written when something is held.
 */
public final class Leaks {

    /** How often each window is opened and closed. */
    public static final int TIMES = Integer.getInteger("leak.times", 20);

    private final Map<String, List<WeakReference<Object>>> seen = new TreeMap<>();

    public static boolean headless() { return "Headless".equals(System.getProperty("glass.platform")) || Boolean.getBoolean("leak.windows"); }

    /** Starts JavaFX once for all tests of the run. */
    public static void start() throws Exception {
        VertBar.prepare();
        Platform.setImplicitExit(false);
        var up = new CountDownLatch(1);
        try {
            Platform.startup(up::countDown);
            up.await();
            fx(() -> { App.fonts(); return null; });
        } catch (IllegalStateException already) {
            // started by another test
        }
    }

    public void watch(Object o) { seen.computeIfAbsent(o.getClass().getSimpleName(), k -> new ArrayList<>()).add(new WeakReference<>(o)); }

    /** What is still held, by class ("ChatWindow 20 of 20"), empty when nothing is. Waits up to 15 s for work under way to let go. */
    public Map<String, String> held() throws Exception {
        for (var i = 0; i < 30 && left() > 0; i++) {
            Thread.sleep(500);
            fx(() -> null);
            System.gc();
        }
        var dump = System.getProperty("leak.dump");
        if (left() > 0 && dump != null && !Files.exists(Path.of(dump)))
            ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(dump, true);
        var out = new TreeMap<String, String>();
        seen.forEach((k, refs) -> { var n = held(refs); if (n > 0) out.put(k, n + " of " + refs.size()); });
        return out;
    }

    private long left() { return seen.values().stream().mapToLong(Leaks::held).sum(); }

    private static long held(List<WeakReference<Object>> refs) { return refs.stream().filter(r -> r.get() != null).count(); }

    public static <T> T fx(Callable<T> c) throws Exception {
        var task = new FutureTask<>(c);
        Platform.runLater(task);
        return task.get(20, TimeUnit.SECONDS);
    }
}
