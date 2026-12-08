package chatsgate.whatsappfx.ui.format;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class PhoneNumbersTest {

    static List<String> found(String s) { return PhoneNumbers.in(s).stream().map(PhoneNumbers.Found::text).toList(); }

    @Test
    void numbersAreFound() {
        for (var n : List.of("+1 555 010 0199", "+1 (555) 010-0199", "+91 98765 43210", "+441632960961", "9876543210",
                "09876 543210", "98765-43210", "555-0123", "(022) 2345 6789", "91 9876543210", "0044 1632 960961"))
            assertEquals(List.of(n), found("call " + n + " today"), n);
        assertEquals(List.of("+1 555 010 0199"), found("Ring +1 555 010 0199."));
        assertEquals(List.of("9876543210"), found("Phone:9876543210, thanks"));
        assertEquals(List.of("9876543210"), found("9876543210 2 times"));
        assertEquals(List.of("9876543210", "9123456780"), found("9876543210 9123456780"));
        assertEquals(List.of("9876543210"), found("(9876543210)"));
    }

    @Test
    void otherDigitsAreNot() {
        for (var s : List.of("2026-12-08", "08/12/2026", "8-12-2026", "08.12.2026", "2026-12-08 14:30", "2019-2024", "10:30-11:45",
                "2*3*4", "1234567*8901234", "3.14159265", "192.168.100.200", "1,000,000", "1 000 000", "Rs.9876543210", "$ 12", "123456",
                "1234567", "12345678901234567890", "4111 1111 1111 1111", "ID1234567890", "1234567890abc", "id_1234567890",
                "#1234567890", "order=9876543210", "9876543210@s.whatsapp.net", "https://example.com/9876543210?p=9876543210",
                "www.example.com/98765-43210", "9876543210%"))
            assertEquals(List.of(), found(s), s);
    }

    @Test
    void theParserMarksThem() {
        var runs = WhatsappFormat.parse("*+1 555 010 0199* or _9876543210_").getFirst().runs();
        assertEquals(new Run("+1 555 010 0199", Run.BOLD | Run.PHONE, "+1 555 010 0199"), runs.getFirst());
        assertEquals(new Run("9876543210", Run.ITALIC | Run.PHONE, "9876543210"), runs.getLast());
        for (var s : List.of("see https://example.com/call/9876543210", "www.example.com/98765-43210", "`9876543210`", "```9876543210```", "2*3*4"))
            assertTrue(WhatsappFormat.parse(s).getFirst().runs().stream().noneMatch(r -> r.is(Run.PHONE)), s);
        assertEquals("call 9876543210", WhatsappFormat.plain("call *9876543210*"));
    }

    @Test
    void matchingAKnownNumber() {
        assertEquals("15550100199", PhoneNumbers.international("+1 (555) 010-0199"));
        assertNull(PhoneNumbers.international("98765 43210"));
        assertTrue(PhoneNumbers.same("098765 43210", "919876543210"));
        assertTrue(PhoneNumbers.same("+91 98765 43210", "919876543210"));
        assertFalse(PhoneNumbers.same("+1 98765 43210", "919876543210"));
        assertFalse(PhoneNumbers.same("555-0123", "15555550123"));
    }
}
