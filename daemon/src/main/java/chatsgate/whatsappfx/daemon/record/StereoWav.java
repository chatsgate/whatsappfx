package chatsgate.whatsappfx.daemon.record;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.file.StandardOpenOption.*;

/**
 * A 16 kHz 16-bit stereo WAV written while the call lasts. The header's sizes are brought up to date every few seconds, so after a
 * crash the file plays up to about that point (players also read past a stale size).
 */
final class StereoWav implements AutoCloseable {

    static final int RATE = 16_000;
    static final long HEADER_EVERY_NS = 5_000_000_000L;

    final FileChannel ch;
    long bytes, headerAt = System.nanoTime();

    StereoWav(FileChannel ch) { this.ch = ch; }

    static StereoWav create(Path p) throws IOException {
        Files.createDirectories(p.getParent());
        var ch = FileChannel.open(p, CREATE, TRUNCATE_EXISTING, WRITE);
        ch.write(header(0));
        return new StereoWav(ch);
    }

    void write(short[] left, short[] right) throws IOException {
        var b = ByteBuffer.allocate(left.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (var i = 0; i < left.length; i++) b.putShort(left[i]).putShort(right[i]);
        ch.write(b.flip());
        bytes += left.length * 4L;
        if (System.nanoTime() - headerAt > HEADER_EVERY_NS) {
            ch.write(header(bytes), 0);
            headerAt = System.nanoTime();
        }
    }

    double seconds() { return bytes / 4.0 / RATE; }

    @Override
    public void close() throws IOException {
        if (!ch.isOpen()) return;
        try (ch) {
            ch.write(header(bytes), 0);
            ch.force(true);
        }
    }

    static ByteBuffer header(long data) {
        var b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(US_ASCII)).putInt((int) (36 + data)).put("WAVEfmt ".getBytes(US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 2).putInt(RATE).putInt(RATE * 4)
                .putShort((short) 4).putShort((short) 16).put("data".getBytes(US_ASCII)).putInt((int) data);
        return b.flip();
    }
}
