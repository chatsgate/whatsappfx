package chatsgate.whatsappfx.daemon.forward;

import datapotter.datahelper.Data;

/** What became of one message forwarded to one chat: sent (and its new id) or not, and how it went or why not. */
@Data
public final class Outcome extends Outcome_A {

    String id;
    String to;
    boolean ok;
    String route;
    String newId;
    String error;
}
