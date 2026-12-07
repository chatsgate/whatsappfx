package chatsgate.whatsappfx.daemon.timeline;

import datapotter.datahelper.Data;

import module java.base;

/**
 * Everything later messages did to one message: the reactions on it, one per person; its newest edit and who sent that; whether it
 * was deleted for everyone and by whom. Whether an edit or delete is allowed to apply is decided against the message itself
 * ({@link Merge}), since only its author may edit it, and in a group an admin may delete it.
 */
@Data
public final class Effect extends Effect_A {

    Map<String, Reaction> reactions = new LinkedHashMap<>();
    String text;
    long editTs;
    boolean editFromMe;
    String editActor;
    boolean deleted;
    boolean revokeFromMe;
    String revokeActor;
}
