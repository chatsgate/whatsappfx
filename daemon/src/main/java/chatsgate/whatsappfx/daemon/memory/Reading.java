package chatsgate.whatsappfx.daemon.memory;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;

/** One look at this process's memory, in MB. */
record Reading(long workingSet, long privateBytes, long heapUsed, long heapCommitted) {

    static Reading now() {
        var p = ProcessMemory.read();
        var h = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        return new Reading(mb(p[0]), mb(p[1]), mb(h.getUsed()), mb(h.getCommitted()));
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
