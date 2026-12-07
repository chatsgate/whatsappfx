package chatsgate.whatsappfx.daemon.timeline;

import datapotter.datahelper.Data;

/** One person's reaction on a message: the last one they sent ({@code actor} is "me" for this number's own). */
@Data
public final class Reaction extends Reaction_A {

    String emoji;
    String actor;
    boolean fromMe;
    long ts;
}
