package chatsgate.whatsappfx.ui.theme;

/**
 * The message area, after WhatsApp's own (PRP 0011): flat soft bubbles on a quiet wallpaper. Light: white incoming, a pale tint of
 * the number's bubble hue outgoing (for green, WhatsApp's pale green), ink near black, times grey. Dark: a slate incoming, a deep
 * calm tint outgoing. The number's colour stays on the frame; these are roles of their own, so the approved sketch roles are unchanged.
 */
final class ChatTones {

    private ChatTones() {}

    static void fill(Recipe s, boolean dark) {
        if (dark) {
            s.at("wall", .175, .012, 240);
            s.put("doodle", "rgba(255,255,255,0.050)");
            s.at("bubIn", .275, .016, 235);
            s.bub("bubOut", .42, .075);
            s.put("bubInk", "#e9edef");
            s.put("bubOutInk", "#e9edef");
            s.put("bubTime", "rgba(233,237,239,0.60)");
            s.put("bubOutTime", "rgba(233,237,239,0.66)");
            s.put("bubShade", "rgba(0,0,0,0.22)");
            s.put("quoteIn", "rgba(0,0,0,0.22)");
            s.put("quoteOut", "rgba(0,0,0,0.20)");
            s.at("reactChip", .275, .016, 235);
            s.at("reactLine", .175, .012, 240);
            s.at("dayChip", .235, .015, 235);
            s.put("dayChipText", "#8696a0");
            s.put("missed", "#f15c6d");
            s.put("callIco", "#8696a0");
            s.put("tickRead", "#53bdeb");
            s.put("deletedInk", "rgba(233,237,239,0.55)");
            s.put("scrim", "rgba(0,0,0,0.45)");
        } else {
            s.at("wall", .935, .012, 85);
            s.put("doodle", "rgba(90,70,40,0.085)");
            s.put("bubIn", "#ffffff");
            s.bub("bubOut", .965, .06);
            s.put("bubInk", "#111b21");
            s.put("bubOutInk", "#111b21");
            s.put("bubTime", "#667781");
            s.put("bubOutTime", "#667781");
            s.put("bubShade", "rgba(11,20,26,0.13)");
            s.put("quoteIn", "rgba(11,20,26,0.05)");
            s.put("quoteOut", "rgba(11,20,26,0.06)");
            s.put("reactChip", "#ffffff");
            s.put("reactLine", "rgba(11,20,26,0.10)");
            s.put("dayChip", "#ffffff");
            s.put("dayChipText", "#54656f");
            s.put("missed", "#ea0038");
            s.put("callIco", "#8696a0");
            s.put("tickRead", "#53bdeb");
            s.put("deletedInk", "#8696a0");
            s.put("scrim", "rgba(0,0,0,0.35)");
        }
    }
}
