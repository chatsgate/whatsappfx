package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;

/** Test speech: 16 kHz mono WAVs read, placed on a timeline into one voice's file, and where speech actually is in them. */
final class SpeechWavs {

    private SpeechWavs() {}

    static short[] read(Path wav) throws IOException {
        var b = ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN);
        for (var pos = 12; pos + 8 <= b.limit(); ) {
            var id = new String(b.array(), pos, 4, StandardCharsets.US_ASCII);
            var len = b.getInt(pos + 4);
            if (id.equals("data")) {
                var s = new short[Math.min(len, b.limit() - pos - 8) / 2];
                b.position(pos + 8);
                b.asShortBuffer().get(s);
                return s;
            }
            pos += 8 + len + (len & 1);
        }
        throw new IOException("no data in " + wav);
    }

    /** A voice of {@code seconds}: each sentence WAV at its start second. Alternating Path, Double. */
    static short[] timeline(double seconds, Object... placed) throws IOException {
        var out = new short[(int) (seconds * 16000)];
        for (var i = 0; i < placed.length; i += 2) {
            var s = read((Path) placed[i]);
            var at = (int) ((Double) placed[i + 1] * 16000);
            System.arraycopy(s, 0, out, at, Math.min(s.length, out.length - at));
        }
        return out;
    }

    /** A compact recording back to 16 kHz stereo samples, left and right interleaved, through ffmpeg. */
    static short[] decodeStereo(Path f) throws Exception {
        var p = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-i", f.toString(), "-f", "s16le", "-ac", "2", "-ar", "16000", "-").start();
        var raw = p.getInputStream().readAllBytes();
        if (p.waitFor() != 0) throw new IOException("ffmpeg could not read " + f);
        var s = new short[raw.length / 2];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        return s;
    }

    static Path write(Path f, short[] pcm) throws IOException {
        Files.write(f, Wav.of(pcm));
        return f;
    }

    /** {first, last} second with speech (20 ms windows louder than 400 RMS); null when none. */
    static double[] span(short[] pcm) {
        double first = -1, last = -1;
        for (var i = 0; i + 320 <= pcm.length; i += 320) {
            double sum = 0;
            for (var j = i; j < i + 320; j++) sum += (double) pcm[j] * pcm[j];
            if (Math.sqrt(sum / 320) > 400) {
                if (first < 0) first = i / 16000.0;
                last = (i + 320) / 16000.0;
            }
        }
        return first < 0 ? null : new double[]{first, last};
    }
}
