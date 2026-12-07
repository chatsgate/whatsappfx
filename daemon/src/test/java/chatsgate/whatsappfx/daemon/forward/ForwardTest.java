package chatsgate.whatsappfx.daemon.forward;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.forward.Fixture.*;
import static org.junit.jupiter.api.Assertions.*;

/** Forwarding over a scratch index and a fake connector: nothing reaches WhatsApp. */
class ForwardTest {

    @Test
    void textGoesInTheOrderItWasWrittenWithItsFormattingAndFromMeSaid() {
        var f = new Fixture();
        f.text(ASHA, "t1", false, ASHA, NOW, "*Bold* plan _today_");
        f.text(ASHA, "t2", true, null, NOW + 10, "~no~ `code`");
        var items = f.read(ASHA, "t2", "t1");
        assertEquals(List.of("t1", "t2"), items.stream().map(Item::id).toList(), "oldest first, whatever order they were picked in");
        var out = Forwards.to(RAVI, items, f, null);
        assertTrue(out.stream().allMatch(Outcome::ok));
        assertEquals(RAVI, f.calls.get(0).get("chat"));
        assertTrue(f.calls.get(0).get("body").toString().contains("*Bold* plan _today_"), "WhatsApp's marks travel as they are");
        assertEquals(false, f.calls.get(0).get("fromMe"));
        assertEquals(true, f.calls.get(1).get("fromMe"), "the connector marks only someone else's message as forwarded");
        assertEquals("NEW1", out.get(0).newId());
    }

    @Test
    void anEditedMessageGoesWithItsNewWords() {
        var f = new Fixture();
        f.text(ASHA, "e1", true, null, NOW, "See you at nine");
        f.protocol(ASHA, "e2", true, NOW + 30, "e1", "MESSAGE_EDIT", "See you at ten");
        var it = f.read(ASHA, "e1").getFirst();
        assertNull(it.refused());
        assertTrue(it.body().toString().contains("See you at ten") && !it.body().toString().contains("nine"), it.body().toString());
    }

    @Test
    void deletedCallsUnknownViewOnceAndPollsAreRefusedWithTheReasonAndNothingIsSent() {
        var f = new Fixture();
        f.text(ASHA, "d1", true, null, NOW, "oops");
        f.protocol(ASHA, "d2", true, NOW + 5, "d1", "REVOKE", null);
        f.message(ASHA, "v1", false, ASHA, NOW + 6, "", "{\"viewOnceMessageV2\":{\"message\":{\"imageMessage\":{\"viewOnce\":true}}}}");
        f.message(ASHA, "p1", false, ASHA, NOW + 7, "when?", "{\"pollCreationMessage\":{\"name\":\"when?\"}}");
        f.message(ASHA, "l1", false, ASHA, NOW + 8, "", "{\"liveLocationMessage\":{\"degreesLatitude\":1.5}}");
        var items = f.read(ASHA, "d1", "v1", "p1", "l1", "nope");
        var why = items.stream().map(Item::refused).toList();
        assertEquals(List.of("a deleted message cannot be forwarded", "a view-once message cannot be forwarded", "a poll cannot be forwarded from here",
                "a live location cannot be forwarded", "not found in this chat"), why);
        var out = Forwards.to(RAVI, items, f, null);
        assertTrue(out.stream().noneMatch(Outcome::ok));
        assertTrue(f.calls.isEmpty(), "nothing refused is sent");
    }

    @Test
    void contactAndLocationGoAsTheyAre() {
        var f = new Fixture();
        f.message(ASHA, "c1", false, ASHA, NOW, "", "{\"contactMessage\":{\"displayName\":\"Ravi\",\"vcard\":\"BEGIN:VCARD\"}}");
        f.message(ASHA, "c2", false, ASHA, NOW + 1, "", "{\"locationMessage\":{\"degreesLatitude\":1.5,\"degreesLongitude\":2.5}}");
        var items = f.read(ASHA, "c1", "c2");
        assertEquals(List.of("contact", "location"), items.stream().map(Item::kind).toList());
        assertTrue(Forwards.to(RAVI, items, f, null).stream().allMatch(o -> o.ok() && o.route().equals(Route.BODY.words)));
    }

    @Test
    void aFreshAttachmentGoesByItsKeysWithoutUploading() {
        var f = new Fixture();
        f.image(ASHA, "i1", false, ASHA, NOW, "the bill");
        var it = f.read(ASHA, "i1").getFirst();
        assertTrue(it.keys() && it.media());
        var o = Forwards.one(it, RAVI, f, NOW + 3600);
        assertTrue(o.ok());
        assertEquals(Route.KEYS.words, o.route());
        assertNull(f.calls.getFirst().get("path"), "no file is uploaded");
    }

    @Test
    void anOlderAttachmentIsUploadedFromTheCopyHereOrDownloadedFirstOrRefusedWhenExpired() throws Exception {
        var f = new Fixture();
        var copy = Files.createTempFile("fw", ".jpg");
        f.image(ASHA, "o1", false, ASHA, NOW, "old with copy");
        f.state(ASHA, "o1", "done", copy.toString());
        f.image(ASHA, "o2", false, ASHA, NOW + 1, "old no copy");
        f.image(ASHA, "o3", false, ASHA, NOW + 2, "expired");
        f.state(ASHA, "o3", "expired", null);
        var later = NOW + Forwards.FRESH_S + 10;
        var items = f.read(ASHA, "o1", "o2", "o3");

        var withCopy = Forwards.one(items.get(0), RAVI, f, later);
        assertEquals(Route.UPLOAD.words, withCopy.route());
        assertEquals(copy.toString(), f.calls.getLast().get("path"));

        f.fetchAnswer = copy.toString();
        var fetched = Forwards.one(items.get(1), RAVI, f, later);
        assertTrue(fetched.ok() && fetched.route().equals(Route.FETCH.words));
        assertEquals(List.of("o2"), f.fetched, "downloaded first, which proves WhatsApp still has it");
        assertNull(f.calls.getLast().get("path"), "then sent by its keys");

        f.fetchAnswer = "!expired: media no longer on WhatsApp servers";
        var gone = Forwards.one(items.get(1), RAVI, f, later);
        assertFalse(gone.ok());
        assertEquals(Forwards.EXPIRED, gone.error(), "a clear message when WhatsApp dropped the file");

        var expired = Forwards.one(items.get(2), RAVI, f, NOW + 10);
        assertFalse(expired.ok());
        assertEquals(Forwards.EXPIRED, expired.error());
        assertEquals(2, f.calls.size(), "nothing was sent for the two that could not go");
    }

    @Test
    void oneFailureDoesNotStopTheRestAndNothingIsRetried() {
        var f = new Fixture();
        f.text(ASHA, "f1", false, ASHA, NOW, "first");
        f.text(ASHA, "f2", false, ASHA, NOW + 1, "second fails");
        f.text(ASHA, "f3", false, ASHA, NOW + 2, "third");
        f.refuse.put("second fails", "server said no");
        var heard = new ArrayList<String>();
        var out = Forwards.to(RAVI, f.read(ASHA, "f1", "f2", "f3"), f, o -> heard.add(o.id() + ":" + o.ok()));
        assertEquals(List.of("f1:true", "f2:false", "f3:true"), heard, "each outcome as it lands");
        assertEquals("server said no", out.get(1).error());
        assertEquals(3, f.calls.size(), "three asked, one each, no second try");
    }

    @Test
    void fiveChatsAtATimeAndOneForAMessageForwardedManyTimes() {
        var f = new Fixture();
        f.text(ASHA, "m1", false, ASHA, NOW, "plain");
        f.message(ASHA, "m2", false, ASHA, NOW + 1, "chain", "{\"extendedTextMessage\":{\"text\":\"chain\",\"contextInfo\":{\"isForwarded\":true,\"forwardingScore\":5}}}");
        f.message(ASHA, "m3", false, ASHA, NOW + 2, "once", "{\"extendedTextMessage\":{\"text\":\"once\",\"contextInfo\":{\"isForwarded\":true,\"forwardingScore\":2}}}");
        assertEquals(5, Forwards.maxChats(f.read(ASHA, "m1", "m3")));
        assertEquals(1, Forwards.maxChats(f.read(ASHA, "m1", "m2")));
        assertEquals(2, f.read(ASHA, "m3").getFirst().score());
    }
}
