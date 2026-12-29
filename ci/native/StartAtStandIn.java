package chatsgate.whatsappfx.core;

import module java.base;

/** The app as it is, but its connector reaches only the invented WhatsApp on this PC. Only for measuring a native build. */
public final class StartAtStandIn {
    public static void main(String[] a) throws Exception {
        InsideJava.work = chatsgate.whatsappfx.cobalt.MainAtStandIn::inside;
        var file = System.getProperty("heapfile");
        if (file != null) Thread.ofPlatform().daemon().name("heap-told").start(() -> tell(Path.of(file)));
        chatsgate.whatsappfx.ui.Launcher.main(a);
    }

    /** Heap held and used, once a second, for the reader outside; and a collection when it asks for one. */
    static void tell(Path file) {
        var rt = Runtime.getRuntime();
        try (var c = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            while (true) { var held = rt.totalMemory(); c.write(ByteBuffer.allocate(24).putLong(held).putLong(held - rt.freeMemory()).putLong(0).flip(), 0); if (Files.deleteIfExists(Path.of(file + ".gc"))) System.gc(); Thread.sleep(1000); }
        } catch (Exception end) { }
    }
}
