package chatsgate.whatsappfx.core;

import module java.base;
import javax.sound.sampled.*;

/** Does Java's sound work here: the devices, a quarter second of silence out of the speaker, a few bytes of the microphone (thrown away). */
final class AudioCheck {
    static void run() throws Exception {
        for (var m : AudioSystem.getMixerInfo()) { var x = AudioSystem.getMixer(m); IO.println("device: " + x.getSourceLineInfo().length + " out, " + x.getTargetLineInfo().length + " in"); }
        var f = new AudioFormat(48000, 16, 1, true, false);
        try (var out = AudioSystem.getSourceDataLine(f)) { out.open(f); out.start(); IO.println("speaker took " + out.write(new byte[24000], 0, 24000)); out.drain(); }
        try (var in = AudioSystem.getTargetDataLine(f)) { in.open(f); in.start(); IO.println("microphone gave " + in.read(new byte[4800], 0, 4800)); }
        var wav = new ByteArrayOutputStream();
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(new byte[9600]), f, 4800), AudioFileFormat.Type.WAVE, wav);
        try (var s = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav.toByteArray())); var clip = AudioSystem.getClip()) { clip.open(s); clip.start(); Thread.sleep(200); IO.println("clip of " + clip.getFrameLength()); }
    }
}
