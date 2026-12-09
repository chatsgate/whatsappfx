package chatsgate.whatsappfx.daemon.memory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What one "free memory" did, in three readings so the two effects are never added together: before to collected is memory the
 * process really gave up; collected to trimmed is pages moved out of RAM, still the process's own, which come back as it is used.
 */
public record Freed(Reading before, Reading collected, Reading trimmed, boolean workingSetTrimmed) {

    public Map<String, Object> map() {
        var out = new LinkedHashMap<String, Object>();
        out.put("before", before.map());
        out.put("afterCollect", collected.map());
        if (workingSetTrimmed) out.put("afterTrim", trimmed.map());
        out.put("summary", summary());
        return out;
    }

    public String summary() {
        if (before.workingSet() < 0)
            return "Memory held by the app's objects: " + before.heapCommitted() + " MB before, " + collected.heapCommitted() + " MB after. Moving pages out of RAM is not possible on this system.";
        var real = "Really released: " + Math.max(0, before.privateBytes() - collected.privateBytes()) + " MB (private " + before.privateBytes() + " to " + collected.privateBytes() + " MB).";
        if (!workingSetTrimmed) return real + " In RAM: " + collected.workingSet() + " MB.";
        return real + " In RAM now: " + trimmed.workingSet() + " MB, was " + before.workingSet() + " MB; the difference was mostly moved out of RAM and returns as the app is used.";
    }
}
