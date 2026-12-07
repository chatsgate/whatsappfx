package chatsgate.whatsappfx.ui.chat;

import datapotter.datahelper.Data;

/** A call row as the bubble draws it, from the summary the daemon's Timeline puts under "call": voice or video, how it ended, which way, its files. */
@Data
public final class CallView extends CallView_A {

    String media;
    String outcome;
    String direction;
    String audio;
    String transcript;
}
