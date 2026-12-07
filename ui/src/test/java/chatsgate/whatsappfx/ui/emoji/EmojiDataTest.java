package chatsgate.whatsappfx.ui.emoji;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** PRP 0016: the emoji table finds a picture for what senders write, and the picker's categories and search. */
class EmojiDataTest {

    final EmojiData d = EmojiData.get();

    @Test
    void picturesForWhatSendersWrite() {
        for (var e : new String[]{"😀", "❤️", "❤", "👍", "👍🏽", "🙏", "🇮🇳", "🇺🇸", "👨‍👩‍👧", "🏳️‍🌈", "1️⃣", "🥚", "🫶", "🏴󠁧󠁢󠁳󠁣󠁴󠁿"})
            assertNotNull(d.cell(e), () -> "a picture for " + e);
        assertNull(d.cell("a"));
        assertNotNull(d.cell("©️")); // (a plain © is never asked for: Emoji draws only runs that start with an emoji character as pictures)
    }

    @Test
    void categoriesInWhatsappsOrder() {
        assertEquals("😀", d.category("Smileys & Emotion").getFirst().emoji());
        for (var c : EmojiData.CATEGORIES) assertFalse(d.category(c).isEmpty(), c);
        var total = EmojiData.CATEGORIES.stream().mapToInt(c -> d.category(c).size()).sum();
        assertTrue(total > 1800 && total < 2000, "base emoji only, no skin-tone variants: " + total);
        assertTrue(d.category("People & Body").stream().noneMatch(e -> e.emoji().codePoints().anyMatch(cp -> cp >= 0x1F3FB && cp <= 0x1F3FF)));
    }

    @Test
    void search() {
        assertTrue(d.search("heart", 50).stream().anyMatch(e -> e.emoji().startsWith("❤")));
        assertTrue(d.search("thumbs up", 5).stream().anyMatch(e -> e.emoji().equals("👍")));
        assertTrue(d.search("FOLDED hands", 5).stream().anyMatch(e -> e.emoji().equals("🙏")));
        assertTrue(d.search("zzzznothing", 5).isEmpty());
    }
}
