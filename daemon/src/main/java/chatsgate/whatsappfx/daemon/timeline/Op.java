package chatsgate.whatsappfx.daemon.timeline;

import datapotter.datahelper.Data;

/**
 * One reaction, edit or delete-for-everyone, read out of the journal line of the message that carries it: {@code target} is the id
 * of the message it changes, {@code ts} in milliseconds (the sender's own time when the message names one), {@code text} the
 * reaction's emoji (empty: taken away) or the edited text.
 */
@Data
public final class Op extends Op_A {

    String id;
    OpKind kind;
    String target;
    boolean fromMe;
    String actor;
    long ts;
    String text;
}
