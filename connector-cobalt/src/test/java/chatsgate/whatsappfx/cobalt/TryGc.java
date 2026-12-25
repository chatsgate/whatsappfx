package chatsgate.whatsappfx.cobalt;

import java.lang.foreign.*;
import java.nio.file.*;
import java.util.*;

/**
 * Garbage collectors on the same course, one after the other: linked and at rest, then a part of a history every 700 ms (the load), then at rest
 * again. Every 100 ms what the process holds (private) and what of it is in RAM. The area is memory over time: MB times seconds. Argument: which
 * ones, by name, and how often each is run.
 */
public final class TryGc {
    private static final Map<String, List<String>> GCS = new LinkedHashMap<>();
    static {
        GCS.put("serial", List.of("-XX:+UseSerialGC"));
        GCS.put("g1", List.of("-XX:+UseG1GC"));
        GCS.put("zgc", List.of("-XX:+UseZGC"));
        GCS.put("zgc-uncommit", List.of("-XX:+UseZGC", "-XX:ZUncommitDelay=5"));
        GCS.put("serial-small-headers", List.of("-XX:+UseSerialGC", "-XX:+UseCompactObjectHeaders"));
        // tuned as javafanboys' resident-apps-memory.md says: ZGC with a soft max near the live data and memory given back at once, G1 with a timer
        for (var soft : List.of(48, 64, 96, 128)) GCS.put("zgc-soft" + soft, List.of("-XX:+UseZGC", "-XX:SoftMaxHeapSize=" + soft + "m", "-XX:ZUncommitDelay=1"));
        GCS.put("zgc-soft64-max160", List.of("-XX:+UseZGC", "-Xmx160m", "-XX:SoftMaxHeapSize=64m", "-XX:ZUncommitDelay=1"));
        var g1 = List.of("-XX:+UseG1GC", "-XX:ParallelGCThreads=2", "-XX:ConcGCThreads=1", "-XX:MarkStackSize=64K", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30");
        GCS.put("g1-tuned", g1);
        for (var s : List.of(15, 60)) GCS.put("g1-" + s + "s", java.util.stream.Stream.concat(g1.stream(), java.util.stream.Stream.of("-XX:G1PeriodicGCInterval=" + s * 1000)).toList());
        GCS.put("g1-tuned-1s", java.util.stream.Stream.concat(g1.stream(), java.util.stream.Stream.of("-XX:G1PeriodicGCInterval=1000")).toList());
        for (var most : List.of(96, 128, 200)) GCS.put("serial-" + most, List.of("-XX:+UseSerialGC", "-Xmx" + most + "m"));
    }
    private static final int PARTS = 24, CHATS = 100, EVERY_MS = 700;
    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup KERNEL = SymbolLookup.libraryLookup("kernel32", Arena.global());

    private record Sample(double at, double held, double inRam) {}

    public static void main(String[] args) throws Exception {
        var chosen = args.length == 0 ? GCS.keySet() : new LinkedHashSet<>(List.of(args[0].split("\\+")));
        var times = args.length > 1 ? Integer.parseInt(args[1]) : 1;
        System.out.println("held = private MB, ram = in RAM MB; area in MB x s over the load alone\n" + "%-22s %9s %9s %9s %9s %9s %9s %9s %8s %9s %7s".formatted("", "rest held", "avg held", "peak held", "area held", "avg ram", "area ram", "end held", "late ms", "ram after", "cpu s"));
        for (var time = 0; time < times; time++) for (var each : chosen) try {
            System.out.println(run(each));
        } catch (Throwable error) {
            System.out.println(each + " STOPPED: " + error.toString().lines().limit(2).toList());
        }
        System.exit(0);
    }

    private static String run(String name) throws Exception {
        var dir = Files.createTempDirectory("standin");
        var samples = Collections.synchronizedList(new ArrayList<Sample>());
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            var command = MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("a.db").toString(), "--spool", dir.resolve("spool").toString());
            var at = command.indexOf("-XX:+UseSerialGC");
            command.remove(at);
            command.addAll(at, GCS.get(name));
            command.add(1, "-Xms8m");
            if (System.getProperty("after") != null) command.add(1, "-Xlog:gc:file=gc-" + name + ".log");
            try (var one = new Lines("java", command, Map.of("WA_STANDIN", server.address, "WHATSAPPFX_DB_KEY", "5a".repeat(32)))) {
                server.link("us", one);
                var begin = System.nanoTime();
                var watcher = Thread.ofPlatform().daemon().start(() -> watch(one.process.pid(), begin, samples));
                Thread.sleep(6000);
                var from = seconds(begin);
                double late = 0;
                for (var part = 0; part < PARTS; part++) {
                    var due = begin + 6_000_000_000L + part * EVERY_MS * 1_000_000L;
                    while (System.nanoTime() < due) Thread.sleep(5);
                    var asked = System.nanoTime();
                    server.tell("{do:history,name:us,id:'H" + part + "',body:" + TrySize.part(part, CHATS, PARTS) + "}");
                    one.message("m" + part + "_" + (CHATS - 1) + "_19");
                    late = Math.max(late, (System.nanoTime() - asked) / 1e6);
                    synchronized (one.all) { one.all.clear(); }
                }
                var to = seconds(begin);
                var cpu = one.process.info().totalCpuDuration().map(d -> d.toMillis() / 1e3).orElse(0.0);
                Thread.sleep(Integer.getInteger("after", 10_000));
                watcher.interrupt();
                watcher.join();
                var all = List.copyOf(samples);
                var rest = all.stream().filter(s -> s.at > from - 2 && s.at < from).mapToDouble(Sample::held).average().orElse(0);
                var load = all.stream().filter(s -> s.at >= from && s.at <= to).toList();
                double areaHeld = 0, areaRam = 0;
                for (var i = 1; i < load.size(); i++) {
                    var dt = load.get(i).at - load.get(i - 1).at;
                    areaHeld += dt * (load.get(i).held + load.get(i - 1).held) / 2;
                    areaRam += dt * (load.get(i).inRam + load.get(i - 1).inRam) / 2;
                }
                Files.write(Path.of("gc-" + name + ".csv"), all.stream().map(s -> "%.2f,%.1f,%.1f".formatted(s.at, s.held, s.inRam)).toList());
                return "%-22s %9.0f %9.0f %9.0f %9.0f %9.0f %9.0f %9.0f %8.0f %9.0f %7.1f".formatted(name, rest, areaHeld / (to - from), load.stream().mapToDouble(Sample::held).max().orElse(0), areaHeld, areaRam / (to - from), areaRam, all.getLast().held, late, all.stream().filter(s -> s.at > to + 5).mapToDouble(Sample::inRam).average().orElse(0), cpu);
            }
        }
    }

    private static double seconds(long begin) { return (System.nanoTime() - begin) / 1e9; }

    private static void watch(long pid, long begin, List<Sample> samples) {
        try (var arena = Arena.ofConfined()) {
            var open = LINKER.downcallHandle(KERNEL.find("OpenProcess").orElseThrow(), FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            var ask = LINKER.downcallHandle(KERNEL.find("K32GetProcessMemoryInfo").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            var process = (MemorySegment) open.invokeExact(0x1000 | 0x10, 0, (int) pid); // query, read
            var counters = arena.allocate(80, 8); // PROCESS_MEMORY_COUNTERS_EX
            while (!Thread.interrupted()) {
                if ((int) ask.invokeExact(process, counters, 80) != 0) samples.add(new Sample(seconds(begin), counters.get(ValueLayout.JAVA_LONG, 72) / 1048576.0, counters.get(ValueLayout.JAVA_LONG, 16) / 1048576.0));
                Thread.sleep(100);
            }
        } catch (InterruptedException over) {
            // enough
        } catch (Throwable error) {
            System.out.println("not measured: " + error);
        }
    }
}
