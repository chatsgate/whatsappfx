package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.CallPhase;
import chatsgate.whatsappfx.daemon.call.CallSession;
import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.daemon.call.PcmTap;

import module java.base;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * Records a call's two voices into a stereo WAV while it lasts (left: this PC's microphone as sent, right: the other side), on one
 * clock that starts with the first sound: a voice whose frames stop gets silence (after half a second missing, or once it is a
 * second behind), so the two stay in step and the file keeps growing. The tap only queues copies; a writer thread does the file.
 * The file is made only when sound comes, so a missed or declined call leaves none. When the call ends the file is closed and
 * {@code after} gets the seconds recorded.
 */
public final class CallRecorder implements PcmTap {

    static final int RATE = 16_000, GAP = RATE / 2, LAG = RATE;
    static final long FRAME_NS = 60_000_000L;

    private record Frame(PcmDirection direction, short[] pcm, long at) {}

    final Path wavPath;
    final DoubleConsumer after;
    final LinkedBlockingQueue<Frame> queue = new LinkedBlockingQueue<>();
    final PcmFifo left = new PcmFifo(), right = new PcmFifo();
    final AtomicBoolean ending = new AtomicBoolean();
    long t0, leftPos, rightPos;
    StereoWav wav;
    boolean broken;

    CallRecorder(Path wavPath, DoubleConsumer after) {
        this.wavPath = wavPath;
        this.after = after;
    }

    /** Taps the call from now until it ends. */
    public static CallRecorder attach(CallSession s, Path wavPath, DoubleConsumer after) {
        var r = new CallRecorder(wavPath, after);
        Thread.ofVirtual().name("call-record").start(r::run);
        s.addTap(r);
        s.onChange(x -> { if (x.phase() == CallPhase.ENDED) { x.removeTap(r); r.end(); } });
        if (s.phase() == CallPhase.ENDED) r.end();
        return r;
    }

    @Override
    public void frame(String callId, PcmDirection direction, short[] samples, long nanoTime) {
        if (!ending.get()) queue.add(new Frame(direction, samples.clone(), nanoTime));
    }

    public void end() { ending.set(true); }

    void run() {
        try {
            while (true) {
                var f = queue.poll(400, MILLISECONDS);
                if (f == null && ending.get() && queue.isEmpty()) break;
                for (; f != null; f = queue.poll()) place(f);
                if (wav != null && !broken) {
                    catchUp(System.nanoTime() - t0);
                    flush();
                }
            }
            if (wav != null && !broken) {
                var longest = Math.max(left.len, right.len);
                left.silence(longest - left.len);
                right.silence(longest - right.len);
                flush();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            Log.warn("call recording stopped: " + e.getMessage());
        } finally {
            close();
        }
    }

    void place(Frame f) throws IOException {
        if (broken) return;
        if (wav == null) {
            t0 = f.at() - FRAME_NS;
            try {
                wav = StereoWav.create(wavPath);
            } catch (IOException e) {
                broken = true;
                Log.warn("call recording could not start: " + e.getMessage());
                return;
            }
        }
        var local = f.direction() == PcmDirection.LOCAL;
        var fifo = local ? left : right;
        var pos = local ? leftPos : rightPos;
        var due = (long) ((f.at() - t0) * (RATE / 1e9)) - f.pcm().length;
        if (due - pos > GAP) {
            fifo.silence((int) (due - pos));
            pos = due;
        }
        fifo.add(f.pcm(), f.pcm().length);
        pos += f.pcm().length;
        if (local) leftPos = pos; else rightPos = pos;
    }

    /** A voice more than a second behind the clock gets silence up to a second behind it. */
    void catchUp(long elapsedNs) {
        var behind = (long) (elapsedNs * (RATE / 1e9)) - LAG;
        if (leftPos < behind) { left.silence((int) (behind - leftPos)); leftPos = behind; }
        if (rightPos < behind) { right.silence((int) (behind - rightPos)); rightPos = behind; }
    }

    void flush() throws IOException {
        var n = Math.min(left.len, right.len);
        if (n > 0) wav.write(left.take(n), right.take(n));
    }

    void close() {
        var seconds = 0.0;
        if (wav != null) {
            try {
                wav.close();
                seconds = wav.seconds();
            } catch (IOException e) {
                Log.warn("call recording not closed cleanly: " + e.getMessage());
                seconds = wav.seconds();
            }
        }
        try {
            after.accept(seconds);
        } catch (RuntimeException e) {
            Log.warn("call recording not filed: " + e);
        }
    }
}
