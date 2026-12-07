package chatsgate.whatsappfx.daemon.transcribe;

import chatsgate.whatsappfx.core.Log;

import module java.base;
import module java.net.http;

import static java.util.concurrent.TimeUnit.*;

/**
 * One voice to Deepgram. The tap's frames go into a ring and return at once; a sender thread sends them in quarter-second
 * pieces, a keep-alive when nothing flows for 4 s, and on the end a CloseStream so the last words come back. A dropped socket is
 * replaced (next key, short backoff) and the audio after Deepgram's last final result is sent again, so words are not lost.
 */
final class DeepgramStream implements SpeechToText.Stream {

    static final int RATE = 16_000, CHUNK = RATE / 4, RESEND_MAX = RATE * 20, FAILS = 3, MAX_DROPS = 8;
    static final long KEEPALIVE_MS = 4000;

    final DeepgramStt dg;
    final SpeechToText.Listener out;
    final DeepgramAssembler assembler;
    final PcmRing ring = new PcmRing(60);
    final Semaphore signal = new Semaphore(0);
    Thread sender;
    volatile boolean closing, failed;
    DeepgramSocket socket;
    long sent;
    int drops;

    DeepgramStream(DeepgramStt dg, SpeechToText.Listener out) {
        this.dg = dg;
        this.out = out;
        this.assembler = new DeepgramAssembler(out);
    }

    DeepgramStream start() {
        sender = Thread.ofVirtual().name("deepgram-send").start(this::run);
        return this;
    }

    @Override
    public void accept(short[] pcm) {
        ring.write(pcm);
        signal.release();
    }

    @Override
    public void close() {
        closing = true;
        signal.release();
        try {
            if (!sender.join(Duration.ofSeconds(15))) sender.interrupt();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        dg.open.remove(this);
    }

    void run() {
        try {
            var lastSend = System.currentTimeMillis();
            while (true) {
                if (socket == null || socket.dead()) {
                    if (closing || !connect()) break;
                    lastSend = System.currentTimeMillis();
                }
                for (var end = ring.position(); sent < end && !socket.dead(); lastSend = System.currentTimeMillis()) send(end);
                if (socket.dead()) continue;
                if (closing) { finish(); break; }
                if (System.currentTimeMillis() - lastSend >= KEEPALIVE_MS) {
                    text("{\"type\":\"KeepAlive\"}");
                    lastSend = System.currentTimeMillis();
                }
                signal.tryAcquire(400, MILLISECONDS);
                signal.drainPermits();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (socket != null) socket.ws.abort();
            assembler.flush();
        }
    }

    void send(long end) throws InterruptedException {
        if (sent < ring.oldest()) { socket.drop(); return; }
        var pcm = ring.cut(sent, Math.min(end, sent + CHUNK));
        var b = ByteBuffer.allocate(pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (var s : pcm) b.putShort(s);
        try {
            socket.ws.sendBinary(b.flip(), true).get(10, SECONDS);
            sent += pcm.length;
        } catch (ExecutionException | TimeoutException e) {
            socket.drop();
        }
    }

    void text(String json) throws InterruptedException {
        try { socket.ws.sendText(json, true).get(10, SECONDS); } catch (ExecutionException | TimeoutException e) { socket.drop(); }
    }

    void finish() throws InterruptedException {
        socket.closing = true;
        try {
            socket.ws.sendText("{\"type\":\"CloseStream\"}", true).get(5, SECONDS);
            socket.closed.get(8, SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            Log.info("deepgram stream closed without its last results: " + e.getClass().getSimpleName());
        }
    }

    /** A socket from where Deepgram's final results stopped; false (the listener told) when none can be had. */
    boolean connect() throws InterruptedException {
        if (socket != null) {
            assembler.flush();
            if (++drops > MAX_DROPS) return fail("Deepgram kept dropping the stream");
        }
        for (var fails = 0; ; ) {
            var key = dg.keys.pick();
            if (key == null) return fail("no Deepgram key accepted");
            var from = Math.max(Math.max(ring.oldest(), ring.position() - RESEND_MAX), (long) (assembler.finalEnd() * RATE));
            var s = new DeepgramSocket(assembler, from / (double) RATE, signal::release);
            try {
                s.ws = dg.http.newWebSocketBuilder().header("Authorization", "Token " + key).connectTimeout(Duration.ofSeconds(8))
                        .buildAsync(dg.uri(), s).get(15, SECONDS);
                socket = s;
                sent = from;
                Log.info("deepgram stream open (" + dg.model + ", key #" + ApiKeys.id(key) + (from > 0 ? ", again from " + from / RATE + " s" : "") + ")");
                return true;
            } catch (ExecutionException | TimeoutException e) {
                var status = status(e);
                if (status == 401 || status == 403) {
                    dg.keys.refuse(key);
                    if (dg.keys.allRefused()) return fail("no Deepgram key accepted (" + status + ")");
                    continue;
                }
                if (status == 400) return fail("Deepgram refused the request (400): model " + dg.model + ", language " + dg.language);
                if (status == 429) dg.keys.rest(key, 15_000);
                if (++fails >= FAILS) return fail(status > 0 ? "Deepgram answered " + status : "Deepgram unreachable (" + root(e) + ")");
                if (closing) return false;
                Thread.sleep(500L << fails);
            }
        }
    }

    boolean fail(String why) {
        failed = true;
        Log.warn("call transcription: " + why);
        out.failed(why);
        return false;
    }

    static int status(Throwable e) {
        for (var c = e; c != null; c = c.getCause()) if (c instanceof WebSocketHandshakeException h) return h.getResponse().statusCode();
        return 0;
    }

    static String root(Throwable e) {
        var c = e;
        while (c.getCause() != null) c = c.getCause();
        return c.getClass().getSimpleName();
    }
}
