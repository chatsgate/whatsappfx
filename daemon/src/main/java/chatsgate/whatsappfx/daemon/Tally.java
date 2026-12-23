package chatsgate.whatsappfx.daemon;

/** What the chat list needs to know of one address's messages. */
final class Tally {

    long newest, messages, attachments;
    /** The name the other side gave themselves, from their messages; only kept for a hidden id. */
    String push;

    Tally copy() {
        var t = new Tally();
        t.newest = newest;
        t.messages = messages;
        t.attachments = attachments;
        t.push = push;
        return t;
    }
}
