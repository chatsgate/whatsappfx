package chatsgate.whatsappfx.daemon.memory;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;

/** One look at this process's memory, in MB. */
public record Reading(long workingSet, long privateBytes, long heapUsed, long heapCommitted) {

    public static Reading now() {
        var p = ProcessMemory.read();
        var h = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        return new Reading(mb(p[0]), mb(p[1]), mb(h.getUsed()), mb(h.getCommitted()));
    }

    /** The memory in RAM where there is no Windows call for it: asked from ps, in MB; -1 when it does not say. Waits for a small program: never on the FX thread. */
    public static long residentElsewhere() {
        if (chatsgate.whatsappfx.wire.Os.WINDOWS) return -1;
        try {
            var p = new ProcessBuilder("ps", "-o", "rss=", "-p", Long.toString(ProcessHandle.current().pid())).redirectErrorStream(true).start();
            var kb = Long.parseLong(new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII).strip());
            return kb >> 10;
        } catch (java.io.IOException | NumberFormatException e) {
            return -1;
        }
    }

    static long mb(long bytes) {
        return bytes < 0 ? -1 : bytes >> 20;
    }

    Map<String, Object> map() {
        var out = new LinkedHashMap<String, Object>();
        if (workingSet >= 0) out.put("workingSetMB", workingSet);
        if (privateBytes >= 0) out.put("privateMB", privateBytes);
        out.put("heapUsedMB", heapUsed);
        out.put("heapCommittedMB", heapCommitted);
        return out;
    }
}
