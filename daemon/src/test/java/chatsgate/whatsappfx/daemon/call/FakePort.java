package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;

/** A {@link PcmPort} from two lambdas, for {@link FakeDevices}. */
final class FakePort implements PcmPort {

    final FrameIo io;
    final Runnable close;
    boolean loudspeaker;

    FakePort(FrameIo io, Runnable close) {
        this.io = io;
        this.close = close;
    }

    @Override
    public void frame(byte[] pcm) throws IOException {
        io.frame(pcm);
    }

    @Override
    public boolean loudspeaker() {
        return loudspeaker;
    }

    @Override
    public void close() {
        close.run();
    }
}
