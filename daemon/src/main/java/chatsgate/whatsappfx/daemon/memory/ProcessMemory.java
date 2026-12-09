package chatsgate.whatsappfx.daemon.memory;

import chatsgate.whatsappfx.wire.Os;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.*;

/** This process as Task Manager counts it, and the Windows call that pages its working set out. Elsewhere: unknown (-1), nothing to trim. */
final class ProcessMemory {

    static final MethodHandle CURRENT, INFO, TRIM;

    static {
        MethodHandle c = null, i = null, t = null;
        if (Os.WINDOWS) {
            var k32 = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
            var l = Linker.nativeLinker();
            c = l.downcallHandle(k32.find("GetCurrentProcess").orElseThrow(), FunctionDescriptor.of(ADDRESS));
            i = l.downcallHandle(k32.find("K32GetProcessMemoryInfo").orElseThrow(), FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT));
            t = l.downcallHandle(k32.find("SetProcessWorkingSetSize").orElseThrow(), FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, JAVA_LONG));
        }
        CURRENT = c;
        INFO = i;
        TRIM = t;
    }

    private ProcessMemory() {}

    /** {working set, private bytes} in bytes; {-1, -1} where they cannot be read. */
    static long[] read() {
        if (INFO == null) return new long[]{-1, -1};
        try (var a = Arena.ofConfined()) {
            var m = a.allocate(80, 8); // PROCESS_MEMORY_COUNTERS_EX on 64 bit: WorkingSetSize at 16, PrivateUsage at 72
            m.set(JAVA_INT, 0, 80);
            if ((int) INFO.invoke((java.lang.foreign.MemorySegment) CURRENT.invoke(), m, 80) == 0) return new long[]{-1, -1};
            return new long[]{m.get(JAVA_LONG, 16), m.get(JAVA_LONG, 72)};
        } catch (Throwable e) {
            return new long[]{-1, -1};
        }
    }

    static boolean trimWorkingSet() {
        if (TRIM == null) return false;
        try {
            return (int) TRIM.invoke((java.lang.foreign.MemorySegment) CURRENT.invoke(), -1L, -1L) != 0;
        } catch (Throwable e) {
            return false;
        }
    }
}
