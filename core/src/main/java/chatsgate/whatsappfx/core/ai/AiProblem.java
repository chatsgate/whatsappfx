package chatsgate.whatsappfx.core.ai;

/** Why there is no draft, in words for the person. Holds no key, no message text and no cause that might. */
final class AiProblem extends Exception {

    AiProblem(String words) { super(words, null, false, false); }
}
