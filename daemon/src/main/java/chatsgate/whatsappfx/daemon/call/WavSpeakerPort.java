package chatsgate.whatsappfx.daemon.call;

import chatsgate.whatsappfx.core.Log;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.file.StandardOpenOption.*;

/** A speaker that records the other side to a 16 kHz mono 16-bit WAV; the header gets its sizes when the call ends. */
final class WavSpeakerPort implements PcmPort {

    final Path path;
    final FileChannel ch;
    long bytes;

    WavSpeakerPort(Path path, FileChannel ch) {
        this.path = path;
        this.ch = ch;
    }

    static WavSpeakerPort open(Path wav) throws IOException {
        if (wav.getParent() != null) Files.createDirectories(wav.getParent());
        var ch = FileChannel.open(wav, CREATE, TRUNCATE_EXISTING, WRITE);
        ch.write(header(0));
        return new WavSpeakerPort(wav, ch);
    }

    @Override
    public synchronized void frame(byte[] pcm) throws IOException {
        if (!ch.isOpen()) throw new IOException("closed");
        ch.write(ByteBuffer.wrap(pcm));
        bytes += pcm.length;
    }

    @Override public boolean test() { return true; }

    @Override
    public synchronized void close() {
        if (!ch.isOpen()) return;
        try (ch) {
            ch.write(header(bytes), 0);
            Log.info("call audio recorded: " + path + " (" + bytes / (2 * PcmTap.SAMPLE_RATE) + " s)");
        } catch (IOException e) {
            Log.warn("call recording not finished: " + path + ": " + e.getMessage());
        }
    }

    static ByteBuffer header(long data) {
        var b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(US_ASCII)).putInt((int) (36 + data)).put("WAVEfmt ".getBytes(US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(PcmTap.SAMPLE_RATE).putInt(PcmTap.SAMPLE_RATE * 2)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes(US_ASCII)).putInt((int) data);
        return b.flip();
    }
}
