package chatsgate.whatsappfx.daemon.call;

import javax.sound.sampled.TargetDataLine;

import java.io.IOException;

/** The microphone, in whatever format it opened, read 60 ms at a time and turned into the call's frames. Its buffer is four frames. */
final class MicPort implements PcmPort {

    static final int BUFFER_FRAMES = 4;

    final TargetDataLine line;
    final MicFrames frames;
    final byte[] chunk;
    final String notice;

    MicPort(OpenedLine<TargetDataLine> o) {
        line = o.line;
        frames = new MicFrames(o.format);
        chunk = new byte[frames.deviceFrameBytes];
        notice = o.notice("Microphone");
        line.start();
    }

    @Override
    public void frame(byte[] pcm) throws IOException {
        while (!frames.next(pcm)) {
            var n = 0;
            while (n < chunk.length) {
                var r = line.read(chunk, n, chunk.length - n);
                if (r <= 0) throw new IOException("the microphone stopped");
                n += r;
            }
            frames.push(chunk, n);
        }
    }

    @Override
    public String notice() { return notice; }

    @Override
    public void close() {
        line.stop();
        line.close();
    }
}
