package chatsgate.whatsappfx.daemon.transcribe;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** The names sent with a call's audio: in order, cleaned, within Groq's 224-token prompt and Deepgram's 500-token keyterms. */
class VocabularyTest {

    @Test
    void theContactFirstThenTheSettingsThenTheChatsUsedMost() {
        var t = Vocabulary.terms("~Asha", List.of("Lake Road", "asha"), List.of("Ravi", "+1 555 0100", "Weekend trip", "", "Ravi"));
        assertEquals(List.of("Asha", "Lake Road", "Ravi", "Weekend trip"), t, "no tilde, no number, each once");
        assertTrue(Vocabulary.terms(null, null, null).isEmpty());
    }

    @Test
    void groqsPromptStaysUnderItsLimitWhateverTheScript() {
        var many = new ArrayList<String>();
        for (var i = 0; i < 300; i++) many.add((i % 3 == 0 ? "ஆஷா" : i % 3 == 1 ? "Ravindranath" : "अनन्या") + i);
        var prompt = Vocabulary.groqPrompt(many);
        assertTrue(Vocabulary.tokens(prompt) <= 224, "estimate " + Vocabulary.tokens(prompt));
        assertTrue(prompt.startsWith("ஆஷா0, Ravindranath1"), prompt);
        assertFalse(prompt.endsWith("."));
        assertNull(Vocabulary.groqPrompt(List.of()));
        assertEquals("Asha, Ravi", Vocabulary.groqPrompt(List.of("Asha", "We are going home today", "Ravi", "Where now?")));
    }

    @Test
    void deepgramGetsAtMostFiftyTermsWithinItsTokens() {
        var many = new ArrayList<String>();
        for (var i = 0; i < 120; i++) many.add("Name" + i);
        var k = Vocabulary.keyterms(many);
        assertEquals(50, k.size());
        assertTrue(k.stream().mapToInt(Vocabulary::tokens).sum() <= 500);
        var long1 = Vocabulary.keyterms(Collections.nCopies(80, "ஆஷா ரவிச்சந்திரன் கிருஷ்ணமூர்த்தி"));
        assertTrue(long1.stream().mapToInt(Vocabulary::tokens).sum() <= 500, "non-Latin names fill the budget sooner");
    }

    @Test
    void theRequestsCarryTheNames() {
        var dg = new DeepgramStt(DeepgramStt.ENDPOINT, ApiKeys.of("deepgram", List.of("k")), "nova-3", "auto", List.of("Asha", "Weekend trip"));
        var uri = dg.uri().toString();
        assertTrue(uri.contains("&keyterm=Asha&keyterm=Weekend+trip"), uri);
        var nova2 = new DeepgramStt(DeepgramStt.ENDPOINT, ApiKeys.of("deepgram", List.of("k")), "nova-2", "auto", List.of("Asha"));
        assertFalse(nova2.uri().toString().contains("keyterm"), "only nova-3 takes keyterms");
        var groq = new GroqEnhancer(GroqEnhancer.ENDPOINT, ApiKeys.of("groq", List.of("k")), "whisper-large-v3", "auto", "Asha, Ravi.");
        var form = new String(groq.form("b", new short[160]).bytes(), StandardCharsets.UTF_8);
        assertTrue(form.contains("name=\"prompt\"\r\n\r\nAsha, Ravi."), form.substring(0, Math.min(400, form.length())));
        var plain = new String(new GroqEnhancer(GroqEnhancer.ENDPOINT, ApiKeys.of("groq", List.of("k")), "whisper-large-v3", "auto").form("b", new short[160]).bytes(), StandardCharsets.UTF_8);
        assertFalse(plain.contains("name=\"prompt\""));
    }
}
