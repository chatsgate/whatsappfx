package chatsgate.whatsappfx.ui.chat;

import datapotter.datahelper.Data;

import module java.base;

/**
 * One message as the window draws it, merged (daemon Timeline): the emoji of its reactions (one per person) and this number's own,
 * whether it was edited or deleted, the message it quotes, a call's summary. {@code text} carries mentions already named (marked for
 * {@link RichText}). Layout marks set by {@link Times#layout}: {@code day} on the first of a calendar day, {@code first} on the first
 * of a run from one sender (it gets the tail and, in a group, the name).
 */
@Data
public final class Msg extends Msg_A {

    String id;
    boolean fromMe;
    long ts;
    String who;
    String sender;
    String text;
    boolean starred;
    String day;
    Pic pic;
    List<String> reactions = new ArrayList<>();
    String myReaction;
    boolean edited;
    boolean deleted;
    String deletedBy;
    String quoteId;
    String quoteText;
    String quoteKind;
    String quoteWho;
    int forwarded;
    CallView call;
    boolean first = true;
    /** The album message this photo or video was sent in, or null. */
    String albumId;
    /** On the row that shows an album: its messages. Empty otherwise. */
    List<Msg> album = new ArrayList<>();

    /** This number's own reaction, or null. */
    String reaction() {
        return myReaction;
    }

    /** The text as a person would copy it: mentions as "@Name", no marks. */
    String plain() {
        return People.plain(text);
    }

    /** A message the menu acts on: not a call, not deleted, not still sending. */
    boolean actionable() {
        return id != null && call == null && !deleted;
    }

    /** Has a menu: an actionable message, or a call with a recording or a transcript. */
    boolean menu() {
        return actionable() || call != null && (call.audio() != null || call.transcript() != null);
    }

    /** Who a run belongs to: this number, or the sender. */
    String runKey() {
        return fromMe ? "me" : String.valueOf(sender);
    }

    Msg copy() {
        return toRecord().toMutable();
    }
}
