package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.SoundList;
import chatsgate.whatsappfx.wire.Paths2;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.LineEvent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The chime for a new message: two quick marimba notes made in memory, or {@code sound.wav} in the app's
 * home if the user drops one there.
 */
public final class Sound {

    static final Path OFF = Paths2.home().resolve("sound.off");
    static final Path CUSTOM = Paths2.home().resolve("sound.wav");

    private Sound() {}

    private static volatile Config config;

    /** The app's one settings object, given at start; the marker files of earlier versions become settings in it. */
    public static void use(Config c) {
        config = c;
        retire(OFF, () -> c.notifyGlobal("sounds", false));
        retire(Paths2.home().resolve("ring.off"), () -> c.callNotice("card"));
    }

    private static void retire(Path marker, Runnable keep) {
        try {
            if (!Files.exists(marker)) return;
            keep.run();
            Files.delete(marker);
        } catch (IOException e) {
            Log.warn("old sound setting not moved: " + e.getMessage());
        }
    }

    /** Are the app's sounds (not the ring) on? */
    public static boolean on() {
        var c = config;
        return c == null || c.notifications() && c.notifyGlobal("sounds");
    }

    /**
     * The file for an event: the settings TOML override ({@code [sounds]} table), else the imported
     * {@code <home>/sounds/<event>.wav}, else null (the caller uses its built-in chime).
     */
    static Path resolve(String event) {
        try {
            var o = chatsgate.whatsappfx.core.Config.load().sounds().get(event);
            if (o != null && !o.isBlank() && Files.isRegularFile(Path.of(o))) return Path.of(o);
        } catch (RuntimeException e) {
            Log.warn("sound override unreadable: " + e);
        }
        return chatsgate.whatsappfx.wire.SoundImport.file(event);
    }

    /** The device that rings and chimes, by the name in the settings; blank is the system default. */
    private static String ringer() {
        var c = config;
        return c == null ? "" : c.ringDevice();
    }

    /** {@code in}, open on the named device, or on the system default when that is not connected or will not open. */
    private static Clip clip(AudioInputStream in, String device) throws Exception {
        var info = SoundList.playback(device);
        if (info != null) try {
            var clip = AudioSystem.getClip(info);
            clip.open(in);
            return clip;
        } catch (LineUnavailableException | IllegalArgumentException e) {
            Log.warn("no sound on '" + device + "', the system default plays it: " + e.getMessage());
        } else if (device != null && !device.isBlank()) Log.info("'" + device + "' is not connected: the system default plays the sound");
        var clip = AudioSystem.getClip();
        clip.open(in);
        return clip;
    }

    /** The two notes of a message, on a device just chosen, so the person hears which one it is. */
    static void sample(String device) {
        Thread.ofVirtual().name("sound-sample").start(() -> {
            try {
                var clip = clip(synth(), device);
                clip.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Exception | LinkageError e) {
                Log.warn("no sound: " + e);
            }
        });
    }

    /** One-shot sound for an event that has an imported or configured file; silent when it has none (the built-in chimes cover message-in only). */
    public static void play(String event) {
        if (!on()) return;
        var f = resolve(event);
        if (f == null) return;
        Thread.ofVirtual().name("sound-" + event).start(() -> {
            try {
                var clip = clip(AudioSystem.getAudioInputStream(f.toFile()), ringer());
                clip.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Exception | LinkageError e) {
                Log.warn("no sound " + event + ": " + e);
            }
        });
    }

    /** Off the calling thread, and never throws: a machine without a sound device just stays quiet. */
    public static void chime() {
        if (!on()) return;
        Thread.ofVirtual().name("chime").start(() -> {
            try {
                var f = resolve("message-in");
                var in = f != null ? AudioSystem.getAudioInputStream(f.toFile()) : Files.isRegularFile(CUSTOM) ? AudioSystem.getAudioInputStream(CUSTOM.toFile()) : synth();
                var clip = clip(in, ringer());
                clip.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) clip.close(); });
                clip.start();
            } catch (Exception | LinkageError e) {
                Log.warn("no sound: " + e);
            }
        });
    }

    static final Path RING_CUSTOM = Paths2.home().resolve("ring.wav");

    /** A ringtone playing in a loop; {@link #stop} ends it from any thread. */
    public static final class Ring {
        private volatile javax.sound.sampled.Clip clip;
        private volatile boolean stopped;

        public void stop() {
            stopped = true;
            var c = clip;
            if (c != null) { c.stop(); c.close(); }
        }
    }

    /**
     * Rings until stopped: a short rising phrase twice, then a pause, over and over ({@code ring.wav} in the app's home
     * replaces it; the call notice setting silences it
). Never throws.
     */
    public static Ring ring() {
        var c = config;
        if (c != null && !c.callNotice().equals("ring")) return new Ring();
        return loop("call-ring", RING_CUSTOM, Sound::ringtone, Sound::ringer);
    }

    /**
     * What the caller hears while the other side rings (PRP 002F), until stopped; it is not sent to anyone. Silent without settings
     * behind it (pictures and tests).
     */
    public static Ring ringback() {
        var c = config;
        return c == null ? new Ring() : loop("call-ringback", null, Sound::ringbackTone, c::callSpeaker);
    }

    private static Ring loop(String event, Path custom, java.util.function.Supplier<AudioInputStream> made, java.util.function.Supplier<String> device) {
        var r = new Ring();
        Thread.ofVirtual().name("ring").start(() -> {
            try {
                var f = resolve(event);
                var in = f != null ? AudioSystem.getAudioInputStream(f.toFile()) : custom != null && Files.isRegularFile(custom) ? AudioSystem.getAudioInputStream(custom.toFile()) : made.get();
                var clip = clip(in, device.get());
                r.clip = clip;
                if (r.stopped) { clip.close(); return; }
                clip.loop(javax.sound.sampled.Clip.LOOP_CONTINUOUSLY);
            } catch (Exception | LinkageError e) {
                Log.warn("no ring: " + e);
            }
        });
        return r;
    }

    // whatsappfx sounds like a soft marimba: the timbre, not just
    // the pitch, tells this app apart from others. A message is a short figure; a call is a longer one that loops.
    static final double[] MARIMBA = {1, 3.93, 9.2}, MARIMBA_W = {1, 0.22, 0.05};

    /** A rolled marimba phrase, twice, then a pause: the call. */
    static AudioInputStream ringtone() {
        float rate = 44_100;
        var out = new ByteArrayOutputStream();
        for (int i = 0; i < 2; i++) {
            for (var hz : new double[] {784.0, 1046.5, 1318.5}) strike(out, rate, hz, 0.11, 0.34, 7, MARIMBA, MARIMBA_W);
            strike(out, rate, 1568.0, 0.36, 0.34, 7, MARIMBA, MARIMBA_W);
            strike(out, rate, 0, 0.14, 0, 1, MARIMBA, MARIMBA_W);
        }
        strike(out, rate, 0, 1.5, 0, 1, MARIMBA, MARIMBA_W);
        var pcm = out.toByteArray();
        return new AudioInputStream(new ByteArrayInputStream(pcm), new AudioFormat(rate, 16, 1, true, false), pcm.length / 2);
    }

    /** The even tone a telephone gives, softly: one second on, three off, its ends rounded so that it does not click. */
    static AudioInputStream ringbackTone() {
        float rate = 44_100;
        int on = (int) rate, all = on * 4, edge = (int) (rate * 0.02);
        var pcm = new byte[all * 2];
        for (int i = 0; i < on; i++) {
            var level = 0.10 * Math.min(1.0, Math.min(i, on - 1 - i) / (double) edge);
            var v = (short) (level * Short.MAX_VALUE * Math.sin(2 * Math.PI * 425 * i / rate));
            pcm[2 * i] = (byte) v;
            pcm[2 * i + 1] = (byte) (v >> 8);
        }
        return new AudioInputStream(new ByteArrayInputStream(pcm), new AudioFormat(rate, 16, 1, true, false), all);
    }

    /** Two quick marimba notes, rising: the message. */
    static AudioInputStream synth() {
        float rate = 44_100;
        var out = new ByteArrayOutputStream();
        strike(out, rate, 1046.5, 0.12, 0.34, 9, MARIMBA, MARIMBA_W);
        strike(out, rate, 1318.5, 0.34, 0.34, 9, MARIMBA, MARIMBA_W);
        var pcm = out.toByteArray();
        return new AudioInputStream(new ByteArrayInputStream(pcm), new AudioFormat(rate, 16, 1, true, false), pcm.length / 2);
    }

    /** One struck note: partials at {@code ratios} of {@code hz}, the higher ones fading faster; {@code hz} 0 is a rest. */
    static void strike(ByteArrayOutputStream out, float rate, double hz, double seconds, double volume, double decay, double[] ratios, double[] weights) {
        int n = (int) (rate * seconds), attack = (int) (rate * 0.004);
        double total = 0;
        for (var w : weights) total += w;
        for (int i = 0; i < n; i++) {
            double t = i / (double) rate, s = 0;
            for (int k = 0; k < ratios.length; k++) s += weights[k] * Math.exp(-decay * (1 + k) * t) * Math.sin(2 * Math.PI * hz * ratios[k] * t);
            short v = (short) (Math.min(1.0, i / (double) attack) * s / total * volume * Short.MAX_VALUE);
            out.write(v & 0xff);
            out.write((v >> 8) & 0xff);
        }
    }
}
