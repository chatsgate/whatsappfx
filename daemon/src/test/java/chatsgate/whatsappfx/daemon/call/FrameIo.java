package chatsgate.whatsappfx.daemon.call;

import java.io.IOException;

@FunctionalInterface
interface FrameIo {
    void frame(byte[] pcm) throws IOException;
}
