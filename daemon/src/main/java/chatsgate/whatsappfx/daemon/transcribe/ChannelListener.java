package chatsgate.whatsappfx.daemon.transcribe;

/**
 * The results of one engine stream of a voice, moved onto the call clock: the stream's audio began at ring position {@code from},
 * and the ring at the voice's origin, known once its first sound came (always before any result).
 */
final class ChannelListener implements SpeechToText.Listener {

    final Channel channel;
    final long from;
    final String engine;

    ChannelListener(Channel channel, long from, String engine) {
        this.channel = channel;
        this.from = from;
        this.engine = engine;
    }

    double base() { return channel.clockOf(from) / (double) Channel.RATE; }

    @Override public void partial(String text, double startSec) { channel.partial(this, text, base() + startSec); }

    @Override public void fin(String text, double startSec, double endSec) { channel.fin(this, text, base() + startSec, base() + endSec); }

    @Override public void failed(String reason) { channel.failed(this, reason); }
}
