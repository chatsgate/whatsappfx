package chatsgate.whatsappfx.core.google;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

class GoogleNamesTest {

    @Test
    void phonesNormalise() {
        assertEquals("15551230001", Phones.e164("+1 (555) 123-0001", null));
        assertEquals("15551230001", Phones.e164("001 555 123 0001", null));
        assertEquals("442079460001", Phones.e164("+44 (0)20 7946 0001", null));
        assertEquals("442079460001", Phones.e164("020 7946 0001", "44"));
        assertNull(Phones.e164("020 7946 0001", ""), "a national number cannot be placed without a country");
        assertEquals("15551230001", Phones.e164("555 123 0001", "1"));
        assertNull(Phones.e164("12345", "1"));
        assertNull(Phones.e164("call me", "1"));
        assertEquals("15551230001", Phones.ofJid("15551230001:7@s.whatsapp.net"));
        assertEquals("15551230001", Phones.ofJid("15551230001"));
        assertNull(Phones.ofJid("status@broadcast"));
    }

    @Test
    void precedenceIsAddressBookThenSavedThenPushThenNumber() {
        assertEquals("Asha Rao", NameRules.display("Asha Rao", "Asha R", null, "ash", "15551230001"));
        assertEquals("Asha R", NameRules.display(null, "Asha R", null, "ash", "15551230001"));
        assertEquals("Shop Ltd", NameRules.display(" ", "", "Shop Ltd", "ash", "15551230001"));
        assertEquals("~ash", NameRules.display(null, null, null, "ash", "15551230001"));
        assertEquals("~ash", NameRules.display(null, null, null, "~ash", "15551230001"));
        assertEquals("+15551230001", NameRules.display(null, null, null, " ", "15551230001"));
        assertTrue(NameRules.isPush("~ash"));
    }

    @Test
    void parsesAPersonAndMatchesByNumber() {
        var json = JsonParser.parseString("""
            {"resourceName":"people/c1","names":[{"displayName":"Asha Rao"}],
             "phoneNumbers":[{"value":"+1 555 123 0001","canonicalForm":"+15551230001"},{"value":"020 7946 0002"},{"value":"x"}]}""").getAsJsonObject();
        var e = PeopleParser.parse(json, "44");
        assertEquals("Asha Rao", e.name());
        assertEquals(java.util.List.of("15551230001", "442079460002"), e.phones());

        assertNull(PeopleParser.parse(JsonParser.parseString("{\"resourceName\":\"people/c2\",\"names\":[{\"displayName\":\"No Phone\"}]}").getAsJsonObject(), "44"));
        var gone = PeopleParser.parse(JsonParser.parseString("{\"resourceName\":\"people/c3\",\"metadata\":{\"deleted\":true}}").getAsJsonObject(), "44");
        assertTrue(gone.deleted());
    }

    @Test
    void lookupIsByDigitsAndSavedContactsBeatOtherContacts() throws Exception {
        var dir = Files.createTempDirectory("wafx-google-test");
        var g = new GoogleContacts(dir);
        g.putForTest("a@example.org", false, new PeopleParser.Entry("people/c1", "Asha Rao", java.util.List.of("15551230001"), false));
        g.putForTest("a@example.org", true, new PeopleParser.Entry("otherContacts/c9", "Asha From Mail", java.util.List.of("15551230001", "15551230009"), false));
        assertEquals("Asha Rao", g.nameFor("15551230001@s.whatsapp.net"));
        assertEquals("Asha Rao", g.nameFor("15551230001:12@s.whatsapp.net"));
        assertEquals("Asha From Mail", g.nameFor("15551230009"));
        assertNull(g.nameFor("15551230002"));
        assertNull(g.nameFor("120363@g.us".replace("@g.us", "x")));
    }

    @Test
    void secretsRoundTripAndAreNotPlain() {
        var key = new byte[32];
        java.util.Arrays.fill(key, (byte) 7);
        var sealed = Secrets.seal("1//refresh-token-sample", key);
        assertFalse(sealed.contains("refresh-token"));
        assertEquals("1//refresh-token-sample", Secrets.open(sealed, key));
        key[0] = 8;
        assertThrows(IllegalStateException.class, () -> Secrets.open(sealed, key));
    }

    @Test
    void readsADesktopClientFile() {
        var c = GoogleOAuth.parseClient("{\"installed\":{\"client_id\":\"abc.apps.googleusercontent.com\",\"client_secret\":\"s\",\"token_uri\":\"https://oauth2.googleapis.com/token\"}}");
        assertEquals("abc.apps.googleusercontent.com", c.clientId());
        assertThrows(IllegalArgumentException.class, () -> GoogleOAuth.parseClient("{\"type\":\"service_account\"}"));
        var url = GoogleOAuth.authUrl(c, "scope a", 5555, "st", GoogleOAuth.challenge("v"));
        assertTrue(url.contains("code_challenge_method=S256") && url.contains("127.0.0.1%3A5555") && url.contains("scope=scope+a"));
    }
}
