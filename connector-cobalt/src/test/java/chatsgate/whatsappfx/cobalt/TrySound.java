package chatsgate.whatsappfx.cobalt;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

/** The sound bridge alone, without a call: who may connect, the beat of an uneven microphone, a clock that runs fast, and the count of packets. */
public final class TrySound {
    private static int bad;

    public static void main(String[] args) throws Exception {
        count();
        try (var all = Executors.newVirtualThreadPerTaskExecutor()) {
            var tests = new LinkedHashMap<String, Future<String>>();
            tests.put("steady", all.submit(() -> beat(60, 0, 100, 0, 0)));
            tests.put("uneven by 40 ms", all.submit(() -> beat(60, 40, 100, 0, 0)));
            tests.put("2% fast", all.submit(() -> beat(58.8, 0, 200, 0, 0)));
            tests.put("2% slow", all.submit(() -> beat(61.2, 0, 200, 0, 0)));
            tests.put("nobody there", all.submit(TrySound::nobody));
            tests.put("wrong token", all.submit(TrySound::stranger));
            for (var test : tests.entrySet()) System.out.println(test.getKey() + ": " + test.getValue().get());
        }
        System.out.println(bad == 0 ? "all good" : bad + " BAD");
        System.exit(0);
    }

    private static String check(boolean good, String text) {
        if (!good) bad++;
        return (good ? "" : "BAD ") + text;
    }

    private static void count() {
        var voice = new VoiceCount();
        for (var number : new int[]{65533, 65534, 65535, 0, 1, 4, 3, 3, 5, 9000, 9001}) voice.arrived(7, number); // 2 is lost, 3 comes late, once more, then a new beginning
        System.out.println(check(voice.received == 9 && voice.lost == 1 && voice.late == 1 && voice.doubled == 1,
                "count: %d received, %d lost, %d late, %d doubled".formatted(voice.received, voice.lost, voice.late, voice.doubled)));
    }

    private static Socket connect(CallSound sound, String token) throws IOException {
        var socket = new Socket(InetAddress.getLoopbackAddress(), sound.port());
        socket.setTcpNoDelay(true);
        socket.getOutputStream().write((token + "\n").getBytes());
        return socket;
    }

    /** A microphone with a frame every {@code period} ms, each late by up to {@code uneven} ms. Every frame has its number in it. */
    private static String beat(double period, int uneven, int frames, long silences, long drops) throws Exception {
        var sound = new CallSound(() -> { });
        try (var socket = connect(sound, sound.token)) {
            Thread.sleep(200);
            Thread.ofPlatform().start(() -> {
                var random = new Random(1);
                var begin = System.nanoTime();
                try {
                    for (var n = 1; n <= frames; n++) {
                        var wait = begin + (long) (n * period * 1e6) + (uneven == 0 ? 0 : random.nextInt(uneven) * 1_000_000L) - System.nanoTime();
                        if (wait > 0) Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
                        var frame = ByteBuffer.allocate(CallSound.BYTES).order(ByteOrder.LITTLE_ENDIAN);
                        while (frame.hasRemaining()) frame.putShort((short) n);
                        socket.getOutputStream().write(frame.array());
                    }
                } catch (IOException | InterruptedException over) {
                    // the end
                }
            });
            var got = new TreeSet<Integer>();
            var out = 0;
            var begin = System.nanoTime();
            var order = true;
            while (got.isEmpty() || got.last() < frames && out < frames * 2) {
                int number = sound.takeAudio().pcm()[0];
                out++;
                if (number == 0) continue;
                order &= got.isEmpty() || number > got.last();
                got.add(number);
            }
            var ms = (System.nanoTime() - begin) / 1e6;
            return check(order && sound.silences <= silences + 1 && got.size() >= frames - drops, "%d of %d frames, %d silences, %d dropped, one every %.1f ms".formatted(got.size(), frames, sound.silences, sound.micDropped, ms / out));
        } finally {
            sound.shutdown();
        }
    }

    private static String nobody() throws Exception {
        var sound = new CallSound(() -> { });
        var begin = System.nanoTime();
        for (var i = 0; i < 20; i++) sound.takeAudio();
        var ms = (System.nanoTime() - begin) / 1e6;
        Thread.ofVirtual().start(() -> {
            try { Thread.sleep(20); } catch (InterruptedException ignored) { }
            sound.shutdown();
        });
        while (sound.takeAudio() != null) if ((System.nanoTime() - begin) / 1e6 > 5000) return check(false, "does not end");
        return check(ms > 1100 && ms < 1500, "20 silent frames in %.0f ms, then the end".formatted(ms));
    }

    private static String stranger() throws Exception {
        var sound = new CallSound(() -> { });
        try (var wrong = connect(sound, "0".repeat(64))) {
            var closed = wrong.getInputStream().read() < 0;
            try (var right = connect(sound, sound.token)) {
                sound.packetArrived(1, 1, 0);
                Thread.sleep(200);
                for (var i = 0; i < 6; i++) sound.offerAudio(new com.github.auties00.cobalt.calls.stream.AudioFrame(new short[320], 0));
                right.setSoTimeout(2000);
                return check(closed && right.getInputStream().readNBytes(CallSound.BYTES * 2).length == CallSound.BYTES * 2, "sent away; the right one is let in and hears");
            }
        } finally {
            sound.shutdown();
        }
    }
}
