package chatsgate.whatsappfx.daemon;

/** What the chat list needs to know of one chat's messages. */
final class Tally {

    long newest, messages, attachments;
    String pn;

    Tally copy() {
        var t = new Tally();
        t.newest = newest;
        t.messages = messages;
        t.attachments = attachments;
        t.pn = pn;
        return t;
    }
}
