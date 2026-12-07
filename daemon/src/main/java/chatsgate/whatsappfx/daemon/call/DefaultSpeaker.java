package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import module java.base;

import static java.lang.foreign.ValueLayout.*;

/**
 * Whether the system's default playback device is worn (headphones, a headset, a handset) or plays into the room, from Windows' Core
 * Audio (the endpoint's form factor), through COM on a thread of its own. Null when it cannot be told: not Windows, or Windows did
 * not say.
 */
final class DefaultSpeaker {

    static final int HEADPHONES = 3, HEADSET = 5, HANDSET = 6, VT_UI4 = 19, VT_LPWSTR = 31;
    static final String CLSID_ENUMERATOR = "BCDE0395-E52F-467C-8E3D-C4579291692E", IID_ENUMERATOR = "A95664D2-9614-4F35-A746-DE8DB63617E6",
            PKEY_FORM_FACTOR = "1DA5D803-D492-4EDD-8C23-E0C0FFEE7F0E", PKEY_FRIENDLY_NAME = "A45C254E-DF1C-4EFD-8020-67D146A850E0";

    private DefaultSpeaker() {}

    static Boolean worn() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) return null;
        var answer = new AtomicReference<Boolean>();
        var t = Thread.ofPlatform().daemon().name("default-speaker").start(() -> {
            try {
                answer.set(probe());
            } catch (Throwable e) {
                Log.info("default speaker: Windows did not say what it is: " + e);
            }
        });
        try {
            t.join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return answer.get();
    }

    static Boolean probe() throws Throwable {
        var ole = SymbolLookup.libraryLookup("ole32", Arena.global());
        var init = fn(ole, "CoInitializeEx", JAVA_INT, ADDRESS, JAVA_INT);
        var create = fn(ole, "CoCreateInstance", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
        var clear = fn(ole, "PropVariantClear", JAVA_INT, ADDRESS);
        var hr = (int) init.invokeExact(MemorySegment.NULL, 0);
        try (var arena = Arena.ofConfined()) {
            var out = arena.allocate(ADDRESS);
            check((int) create.invokeExact(guid(arena, CLSID_ENUMERATOR), MemorySegment.NULL, 0x17, guid(arena, IID_ENUMERATOR), out), "no device enumerator");
            var enumerator = out.get(ADDRESS, 0);
            try {
                check((int) method(enumerator, 4, JAVA_INT, JAVA_INT, ADDRESS).invokeExact(enumerator, 0, 0, out), "no default playback device");
                var device = out.get(ADDRESS, 0);
                try {
                    check((int) method(device, 4, JAVA_INT, ADDRESS).invokeExact(device, 0, out), "no property store");
                    var store = out.get(ADDRESS, 0);
                    try {
                        var factor = value(arena, store, clear, PKEY_FORM_FACTOR, 0);
                        var name = value(arena, store, clear, PKEY_FRIENDLY_NAME, 14);
                        Log.info("default speaker: " + name + ", form factor " + factor);
                        return factor instanceof Integer f ? f == HEADPHONES || f == HEADSET || f == HANDSET : null;
                    } finally {
                        release(store);
                    }
                } finally {
                    release(device);
                }
            } finally {
                release(enumerator);
            }
        } finally {
            if (hr >= 0) fn(ole, "CoUninitialize", null).invokeExact();
        }
    }

    /** IPropertyStore::GetValue: a VT_UI4 as an Integer, a VT_LPWSTR as a String, anything else null. */
    static Object value(Arena arena, MemorySegment store, MethodHandle clear, String fmtid, int pid) throws Throwable {
        var key = arena.allocate(20, 4);
        MemorySegment.copy(guid(arena, fmtid), 0, key, 0, 16);
        key.set(JAVA_INT, 16, pid);
        var pv = arena.allocate(24, 8);
        if ((int) method(store, 5, ADDRESS, ADDRESS).invokeExact(store, key, pv) < 0) return null;
        try {
            return switch (pv.get(JAVA_SHORT, 0)) {
                case VT_UI4 -> pv.get(JAVA_INT, 8);
                case VT_LPWSTR -> pv.get(ADDRESS, 8).reinterpret(Long.MAX_VALUE).getString(0, StandardCharsets.UTF_16LE);
                default -> null;
            };
        } finally {
            var ignored = (int) clear.invokeExact(pv);
        }
    }

    static MethodHandle fn(SymbolLookup lib, String name, MemoryLayout result, MemoryLayout... args) {
        var d = result == null ? FunctionDescriptor.ofVoid(args) : FunctionDescriptor.of(result, args);
        return Linker.nativeLinker().downcallHandle(lib.find(name).orElseThrow(), d);
    }

    /** Entry {@code index} of a COM object's vtable, called with the object first. */
    static MethodHandle method(MemorySegment self, int index, MemoryLayout... args) {
        var vtable = self.reinterpret(8).get(ADDRESS, 0).reinterpret(8L * (index + 1));
        var all = new MemoryLayout[args.length + 1];
        all[0] = ADDRESS;
        System.arraycopy(args, 0, all, 1, args.length);
        return Linker.nativeLinker().downcallHandle(vtable.get(ADDRESS, 8L * index), FunctionDescriptor.of(JAVA_INT, all));
    }

    static void release(MemorySegment self) throws Throwable {
        var ignored = (int) method(self, 2).invokeExact(self);
    }

    static void check(int hr, String what) {
        if (hr < 0) throw new IllegalStateException(what + " (0x" + Integer.toHexString(hr) + ")");
    }

    static MemorySegment guid(Arena arena, String s) {
        var u = UUID.fromString(s);
        var g = arena.allocate(16, 4);
        var hi = u.getMostSignificantBits();
        g.set(JAVA_INT_UNALIGNED, 0, (int) (hi >>> 32));
        g.set(JAVA_SHORT_UNALIGNED, 4, (short) (hi >>> 16));
        g.set(JAVA_SHORT_UNALIGNED, 6, (short) hi);
        var lo = u.getLeastSignificantBits();
        for (var i = 0; i < 8; i++) g.set(JAVA_BYTE, 8 + i, (byte) (lo >>> (56 - 8 * i)));
        return g;
    }
}
