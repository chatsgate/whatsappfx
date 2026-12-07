package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** Who counts as one of this app's own numbers: its phone-number jids and LIDs, any device, nothing else. */
class OwnNumbersTest {

    final List<String> ids = new CopyOnWriteArrayList<>(List.of("15550001111:36@s.whatsapp.net", "99990001111:36@lid", "15550002222@s.whatsapp.net"));
    final OwnNumbers own = new OwnNumbers(() -> ids);

    @Test
    void ownNumbersByPhoneOrLidAnyDevice() {
        assertTrue(own.test("15550001111@s.whatsapp.net"));
        assertTrue(own.test("15550001111:7@s.whatsapp.net"));
        assertTrue(own.test("99990001111@lid"));
        assertTrue(own.test("99990001111:2@lid"));
        assertTrue(own.test("15550002222@s.whatsapp.net"));
    }

    @Test
    void everyoneElseIsNot() {
        assertFalse(own.test("15550009999@s.whatsapp.net"), "a stranger");
        assertFalse(own.test("15550001111@lid"), "the same digits as a LID are someone else");
        assertFalse(own.test("99990001111@s.whatsapp.net"), "the same digits as a phone number are someone else");
        assertFalse(own.test("15550001111@g.us"), "a group");
        assertFalse(own.test("status@broadcast"));
        assertFalse(own.test(null), "not known is not own");
        assertFalse(own.test(""));
        assertFalse(own.test("15550001111"), "no server");
    }

    @Test
    void noLinkedNumberMeansNoOne() {
        ids.clear();
        assertFalse(own.test("15550001111@s.whatsapp.net"));
    }
}
