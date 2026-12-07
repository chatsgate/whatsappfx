package chatsgate.whatsappfx.daemon.transcribe;

/** A whole-utterance recogniser: audio in, text out. Blocking. */
@FunctionalInterface
public interface Decoder {
    String decode(float[] samples16k) throws Exception;
}
