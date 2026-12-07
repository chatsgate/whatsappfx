package chatsgate.whatsappfx.daemon.transcribe;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static java.nio.charset.StandardCharsets.US_ASCII;

/** 16 kHz mono 16-bit samples as the bytes of a WAV file. */
public final class Wav {

    private Wav() {}

    public static byte[] of(short[] pcm) {
        var data = pcm.length * 2;
        var b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(US_ASCII)).putInt(36 + data).put("WAVEfmt ".getBytes(US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(16_000).putInt(32_000)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes(US_ASCII)).putInt(data);
        for (var s : pcm) b.putShort(s);
        return b.array();
    }
}
