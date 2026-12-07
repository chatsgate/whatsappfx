package chatsgate.whatsappfx.daemon.call;

import module java.base;

/** The connector's side of one call's audio socket, as callengine_audio.go speaks it: a token line, then 1920-byte frames. */
final class FakeConnectorAudio implements AutoCloseable {

    final ServerSocket server;
    final String token = "ab".repeat(32);
    final BlockingQueue<byte[]> fromDaemon = new LinkedBlockingQueue<>();
    final CompletableFuture<Socket> admitted = new CompletableFuture<>();

    FakeConnectorAudio() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(this::serve);
    }

    int port() { return server.getLocalPort(); }

    void serve() {
        try {
            var s = server.accept();
            var in = s.getInputStream();
            var line = in.readNBytes(token.length() + 1);
            if (!new String(line, StandardCharsets.US_ASCII).equals(token + "\n")) { s.close(); return; }
            admitted.complete(s);
            var f = new byte[CallAudio.FRAME_BYTES];
            while (in.readNBytes(f, 0, f.length) == f.length) fromDaemon.add(f.clone());
        } catch (IOException e) {
            admitted.completeExceptionally(e);
        }
    }

    void send(byte[] frame) throws Exception {
        admitted.get(3, TimeUnit.SECONDS).getOutputStream().write(frame);
    }

    /** The next frame the daemon sent whose first sample is {@code value}, skipping others; null after a few seconds. */
    byte[] nextWith(short value) throws InterruptedException {
        var until = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < until) {
            var f = fromDaemon.poll(100, TimeUnit.MILLISECONDS);
            if (f != null && FakeDevices.first(f) == value) return f;
        }
        return null;
    }

    @Override
    public void close() throws IOException {
        server.close();
        if (admitted.isDone() && !admitted.isCompletedExceptionally()) admitted.join().close();
    }
}
