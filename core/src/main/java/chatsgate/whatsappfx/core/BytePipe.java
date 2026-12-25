package chatsgate.whatsappfx.core;

import module java.base;

/** Bytes from any thread to any other, never full. Java's own PipedInputStream fails when the thread that wrote last has ended. */
final class BytePipe {
    private final BlockingQueue<byte[]> pieces = new LinkedBlockingQueue<>();
    private volatile boolean closed;

    void put(byte[] piece) { if (piece.length > 0) pieces.add(piece); }

    /** The end: what was put before is still read. */
    void end() {
        closed = true;
        pieces.add(new byte[0]);
    }

    final OutputStream out = new OutputStream() {
        @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }

        @Override
        public void write(byte[] from, int at, int length) throws IOException {
            if (closed) throw new IOException("the pipe is closed");
            put(Arrays.copyOfRange(from, at, at + length));
        }

        @Override public void close() { end(); }
    };

    final InputStream in = new InputStream() {
        private byte[] piece = {};
        private int at;

        @Override
        public int read() throws IOException {
            var one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] into, int from, int length) throws IOException {
            if (length == 0) return 0;
            try {
                if (at == piece.length) {
                    piece = pieces.take();
                    at = 0;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
            if (piece.length == 0) {
                pieces.add(piece); // the end stays the end
                return -1;
            }
            var some = Math.min(length, piece.length - at);
            System.arraycopy(piece, at, into, from, some);
            at += some;
            return some;
        }

        @Override public int available() { return piece.length - at; }
    };
}
