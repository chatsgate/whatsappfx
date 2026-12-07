package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A pretend call engine, for building the call window and the audio tap with no account and no sound device: a call
 * connects after a moment, a placed one rings first, and while active both taps get frames every 60 ms: silence, or the
 * speech of a WAV file (environment WHATSAPPFX_STUB_WAV_REMOTE and WHATSAPPFX_STUB_WAV_LOCAL, or {@link #withWavs}).
 */
public final class StubCallEngine implements CallControl {

    public static final StubCallEngine INSTANCE = new StubCallEngine(env("WHATSAPPFX_STUB_WAV_LOCAL"), env("WHATSAPPFX_STUB_WAV_REMOTE"), 60);

    final Path local, remote;
    final long frameMs;

    private StubCallEngine(Path local, Path remote, long frameMs) {
        this.local = local;
        this.remote = remote;
        this.frameMs = frameMs;
    }

    /** A stub that plays the files (either may be null) every {@code frameMs} (60 is real time; a test goes faster). */
    public static StubCallEngine withWavs(Path local, Path remote, long frameMs) { return new StubCallEngine(local, remote, frameMs); }

    static Path env(String name) {
        var v = System.getenv(name);
        return v == null || v.isBlank() || !Files.isRegularFile(Path.of(v)) ? null : Path.of(v);
    }

    @Override public boolean canAnswer() { return true; }
    @Override public boolean canPlace() { return true; }

    @Override
    public CallSession answer(String chat, String callId, boolean video) {
        return new StubCallSession(callId, chat, video, false, wav(local), wav(remote), frameMs).start();
    }

    @Override
    public CallSession place(String chat, boolean video) {
        return new StubCallSession("stub-" + Long.toHexString(System.nanoTime()), chat, video, true, wav(local), wav(remote), frameMs).start();
    }

    static WavFrames wav(Path p) {
        try { return p == null ? null : new WavFrames(p); } catch (IOException e) { throw new IllegalStateException(e); }
    }
}
