package chatsgate.whatsappfx.daemon.timeline;

import datapotter.datahelper.Data;

/** The message a reply quotes, as the reply itself carries it: its id, its sender, its text and what kind it is (image, document ...). */
@Data
public final class Quote extends Quote_A {

    String id;
    String sender;
    String text;
    String kind;
}
