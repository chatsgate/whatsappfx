import chatsgate.whatsappfx.daemon.transcribe.Decoder;
import chatsgate.whatsappfx.daemon.transcribe.SegmentingStt;
import chatsgate.whatsappfx.daemon.transcribe.SherpaServer;
import chatsgate.whatsappfx.daemon.transcribe.SpeechToText;

import module java.base;

/**
 * Checks what one side of a test call heard (a WAV the call recorded, 16 kHz mono 16-bit) through the app's own transcription:
 * prints what was said and when, the longest silence between speech, and passes when enough of the expected words came through
 * and, with --mute-seconds N, a silence of about N seconds sits between speech (the other side muted).
 *
 * <p>java -cp ui/target/whatsappfx.jar ci/CallCheck.java --server EXE --model DIR --wav FILE --words a,b,c [--need 2] [--mute-seconds N]
 */
public class CallCheck {

    public static void main(String[] a) throws Exception {
        var o = options(a);
        var pcm = read(Path.of(o.get("wav")));
        var words = List.of(o.get("words").toLowerCase(Locale.ROOT).split(","));
        var need = Integer.parseInt(o.getOrDefault("need", "2"));
        var mute = Double.parseDouble(o.getOrDefault("mute-seconds", "0"));
        var lines = transcribe(pcm, Path.of(o.get("server")), Path.of(o.get("model")));
        var text = String.join(" ", lines).toLowerCase(Locale.ROOT);
        var heard = words.stream().filter(text::contains).toList();
        var gap = longestGap(pcm);
        System.out.printf("wav: %s, %.1f s, speech %.1f s%n", o.get("wav"), pcm.length / 16000.0, speechSeconds(pcm));
        lines.forEach(l -> System.out.println("heard: " + l));
        System.out.printf("expected words found: %s of %s (need %d)%n", heard, words, need);
        System.out.printf("longest silence between speech: %.1f s at %.1f s%n", gap[0], gap[1]);
        var ok = heard.size() >= need && (mute <= 0 || gap[0] >= mute - 2.0);
        if (mute > 0) System.out.printf("mute check: want a silence of about %.0f s: %s%n", mute, gap[0] >= mute - 2.0 ? "yes" : "NO");
        System.out.println(ok ? "PASS" : "FAIL");
        System.exit(ok ? 0 : 1);
    }

    static Map<String, String> options(String[] a) {
        var m = new HashMap<String, String>();
        for (var i = 0; i + 1 < a.length; i += 2) m.put(a[i].replaceFirst("^--", ""), a[i + 1]);
        for (var k : List.of("server", "model", "wav", "words")) if (!m.containsKey(k)) throw new IllegalArgumentException("--" + k + " is required");
        return m;
    }

    static List<String> transcribe(short[] pcm, Path exe, Path model) throws Exception {
        var lines = Collections.synchronizedList(new ArrayList<String>());
        try (var server = SherpaServer.start(exe, model, 2); var stt = new SegmentingStt(CompletableFuture.completedFuture((Decoder) server))) {
            var stream = stt.open(new SpeechToText.Listener() {
                @Override public void partial(String text, double startSec) {}
                @Override public void fin(String text, double startSec, double endSec) { lines.add(String.format("%5.1f s  %s", startSec, text)); }
            });
            for (var i = 0; i < pcm.length; i += 960) stream.accept(Arrays.copyOfRange(pcm, i, Math.min(pcm.length, i + 960)));
            stream.close();
        }
        return lines;
    }

    static short[] read(Path wav) throws IOException {
        var b = ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN);
        var pos = 12;
        while (pos + 8 <= b.limit()) {
            var id = new String(b.array(), pos, 4, StandardCharsets.US_ASCII);
            var len = b.getInt(pos + 4);
            if (id.equals("data")) {
                var n = Math.min(len, b.limit() - pos - 8) / 2;
                var s = new short[n];
                b.position(pos + 8);
                b.asShortBuffer().get(s);
                return s;
            }
            pos += 8 + len + (len & 1);
        }
        throw new IOException("no data in " + wav);
    }

    static boolean loud(short[] pcm, int from) {
        double sum = 0;
        var to = Math.min(pcm.length, from + 960);
        for (var i = from; i < to; i++) sum += (double) pcm[i] * pcm[i];
        return Math.sqrt(sum / Math.max(1, to - from)) > 300;
    }

    static double speechSeconds(short[] pcm) {
        var n = 0;
        for (var i = 0; i < pcm.length; i += 960) if (loud(pcm, i)) n++;
        return n * 0.06;
    }

    /** {seconds, start} of the longest quiet stretch that has speech on both sides. */
    static double[] longestGap(short[] pcm) {
        int best = 0, bestAt = 0, run = 0, runAt = 0;
        var seenSpeech = false;
        for (var i = 0; i < pcm.length; i += 960) {
            if (loud(pcm, i)) {
                if (seenSpeech && run > best) { best = run; bestAt = runAt; }
                seenSpeech = true;
                run = 0;
            } else if (seenSpeech) {
                if (run++ == 0) runAt = i;
            }
        }
        return new double[]{best * 0.06, bestAt / 16000.0};
    }
}
