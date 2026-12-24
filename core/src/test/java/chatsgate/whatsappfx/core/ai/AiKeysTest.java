package chatsgate.whatsappfx.core.ai;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** An invented key in the tests' scratch home. Only on Windows: on a Mac the session key would be the real Keychain's. */
class AiKeysTest {

    @Test void sealedOnDiskAndOpenedAgain() throws Exception {
        assumeTrue(chatsgate.whatsappfx.wire.Os.WINDOWS);
        assertNull(AiKeys.put(AiProvider.GROQ, "  invented-key-789 "));
        assertTrue(AiKeys.has(AiProvider.GROQ));
        assertFalse(AiKeys.has(AiProvider.OPENAI));
        var onDisk = Files.readString(AiKeys.file());
        assertFalse(onDisk.contains("invented"), onDisk);
        assertEquals("invented-key-789", AiKeys.open(AiProvider.GROQ));
        assertNotNull(AiKeys.put(AiProvider.GROQ, "two words"));
        assertNotNull(AiKeys.put(AiProvider.GROQ, " "));
        assertEquals("invented-key-789", AiKeys.open(AiProvider.GROQ), "a refused one changes nothing");
        assertNull(AiKeys.remove(AiProvider.GROQ));
        assertFalse(AiKeys.has(AiProvider.GROQ));
        assertNull(AiKeys.open(AiProvider.GROQ));
    }

    @Test void noSafeStoreMeansNoKey() {
        assertNotNull(AiKeys.unsafe(false, "none"));
        assertNotNull(AiKeys.unsafe(true, "plain"));
        assertNull(AiKeys.unsafe(true, "dpapi"));
        assertNull(AiKeys.unsafe(true, "keychain"));
    }
}
