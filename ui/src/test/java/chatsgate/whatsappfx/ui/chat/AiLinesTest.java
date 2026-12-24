package chatsgate.whatsappfx.ui.chat;

import chatsgate.whatsappfx.core.ai.AiLine;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What of a chat goes to the AI provider: words only, and nobody's number. Invented people and numbers. */
class AiLinesTest {

    static Msg msg(String sender, String who, String text) { return new Msg().id(UUID.randomUUID().toString()).sender(sender).who(who).fromMe(sender == null).text(text); }

    @Test void twoPeople() {
        var in = List.of(msg("15550100001@s.whatsapp.net", "Asha", "Too old"), msg(null, null, "Nine?"), msg("15550100001@s.whatsapp.net", "Asha", "Yes, call +1 555 010 0001 or wa.me/15550100001 at 9:40"),
                msg("x", "Asha", "This message was deleted").deleted(true), msg("x", "Asha", "voice call").call(new CallView()), msg("x", "Asha", "").pic(new Pic().kind("image")), msg("x", "Asha", "📎 document  plan.pdf"),
                msg("15550100001@s.whatsapp.net", "Asha", "The view").pic(new Pic().kind("image")));
        assertEquals(List.of(new AiLine("Me", "Nine?"), new AiLine("Them", "Yes, call [phone number] or wa.me/[phone number] at 9:40"), new AiLine("Them", "The view")), AiLines.of(in, false, 3));
    }

    @Test void aGroupHasNoNames() {
        var tag = People.OPEN + "@Ravi" + People.CLOSE;
        var in = List.of(msg("1@lid", "Meera", "Is " + tag + " coming?"), msg("2@lid", "Ravi", "Yes. And " + People.OPEN + "@Lena" + People.CLOSE + "? Or @15550100009?"), msg("1@lid", "Meera", "Good"));
        assertEquals(List.of(new AiLine("Person 1", "Is @Person 2 coming?"), new AiLine("Person 2", "Yes. And @someone? Or @someone?"), new AiLine("Person 1", "Good")), AiLines.of(in, true, 20));
    }

    @Test void draftsStayWithTheirChat() {
        var k = new AiDrafts.Kept(true, "say yes", "Yes.", null, "");
        AiDrafts.keep("one", "a@lid", k);
        assertEquals(AiDrafts.NONE, AiDrafts.take("one", List.of("b@lid")));
        assertEquals(AiDrafts.NONE, AiDrafts.take("two", List.of("a@lid")));
        assertEquals(k, AiDrafts.take("one", List.of("15550100001@s.whatsapp.net", "a@lid")));
        assertEquals(AiDrafts.NONE, AiDrafts.take("one", List.of("a@lid")), "handed over once");
        AiDrafts.keep("one", "a@lid", k);
        AiDrafts.back("one", "a@lid", "not sent");
        assertEquals("Yes.", AiDrafts.take("one", List.of("a@lid")).draft());
        AiDrafts.back("one", "a@lid", "not sent");
        assertEquals("not sent", AiDrafts.take("one", List.of("a@lid")).draft());
    }
}
