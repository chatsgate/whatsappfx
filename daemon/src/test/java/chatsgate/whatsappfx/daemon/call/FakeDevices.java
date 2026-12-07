package chatsgate.whatsappfx.daemon.call;

import module java.base;

/**
 * Stand-in sound devices: the "microphone" yields a constant tone level every 60 ms, the "speaker" keeps what it is given. No
 * real device is ever opened, which is the rule for tests here.
 */
final class FakeDevices implements SoundDevices {

    final AtomicInteger micOpened = new AtomicInteger(), micClosed = new AtomicInteger(), speakerOpened = new AtomicInteger(), speakerClosed = new AtomicInteger();
    final BlockingQueue<byte[]> played = new LinkedBlockingQueue<>();
    volatile short level = 1000;
    volatile boolean failMicrophone, failSpeaker;

    @Override
    public PcmPort microphone(String callId, String peer) throws Exception {
        if (failMicrophone) throw new IllegalStateException("no microphone in this test");
        micOpened.incrementAndGet();
        var open = new AtomicBoolean(true);
        return port(f -> {
            if (!open.get()) throw new IOException("closed");
            sleep(60);
            fill(f, level);
        }, () -> { open.set(false); micClosed.incrementAndGet(); });
    }

    @Override
    public PcmPort speaker(String callId, String peer) {
        if (failSpeaker) throw new IllegalStateException("no speaker in this test");
        speakerOpened.incrementAndGet();
        return port(f -> played.add(f.clone()), speakerClosed::incrementAndGet);
    }

    @Override
    public String describe() { return "fake devices"; }

    static PcmPort port(FrameIo io, Runnable close) {
        return new FakePort(io, close);
    }

    static void fill(byte[] f, short v) {
        for (var i = 0; i < f.length; i += 2) { f[i] = (byte) v; f[i + 1] = (byte) (v >> 8); }
    }

    static byte[] frame(short v) {
        var f = new byte[CallAudio.FRAME_BYTES];
        fill(f, v);
        return f;
    }

    static short first(byte[] f) {
        return (short) ((f[0] & 0xff) | (f[1] << 8));
    }

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
