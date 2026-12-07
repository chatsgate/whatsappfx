package chatsgate.whatsappfx.ui.emoji;

import datapotter.datahelper.Data;

/** One emoji of the picker: its characters, its place in the sheet, its category, and the names it is found by (lower case). */
@Data
public final class EmojiEntry extends EmojiEntry_A {

    String emoji;
    int x;
    int y;
    String category;
    String names;
}
