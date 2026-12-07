package chatsgate.whatsappfx.ui.theme;

import static chatsgate.whatsappfx.ui.theme.Oklch.alpha;

/** The light half of the sketch's recipe (000Z03, spec light), role by role. */
final class Light {

    private Light() {}

    static void fill(Recipe s) {
        s.n("app", .992, .001); s.n("rail", .94, .004); s.n("side", .992, .001); s.n("head", .998, .001); s.n("headB", .96, .004);
        s.n("chat", .955, .004); s.n("chatB", .93, .005); s.n("line", .895, .004); s.n("hover", .965, .003); s.n("sel", .93, .006);
        s.put("input", "#ffffff"); s.n("search", .955, .003); s.n("chip", .94, .004); s.own("chipOn", .91, .07); s.own("chipOnText", .38, .12);
        s.put("day", "#ffffff"); s.n("dayText", .46); s.put("inT", "#ffffff"); s.n("inB", .982, .002); s.bub("outT", .95, .06); s.bub("outB", .90, .09);
        s.n("text", .21); s.bub("outText", .20, .03); s.n("muted", .47); s.n("timeIn", .49); s.bub("timeOut", .40, .08);
        s.at("tick", .45, .14, 250); s.own("accInk", .46, .14); s.own("onAcc", .18, .04);
        s.put("card", "#ffffff"); s.n("cardB", .962, .003); s.own("cardLabel", .44, .13); s.n("cardTitle", .21); s.n("cardText", .32);
        s.n("cardDim", .47); s.n("cardStack", .91, .004); s.put("ccBg", alpha(s.acc(), .20)); s.own("ccText", .36, .11); s.n("replyBg", .945, .003);
        s.put("okBg", "rgba(33,192,99,0.20)"); s.put("okText", "#0b5a2c"); s.put("noBg", "rgba(234,0,56,0.12)"); s.put("noText", "#98002a");
        s.put("locBg", "rgba(227,179,65,0.22)"); s.put("locText", "#6b4a00");
        s.n("callBg", .992, .001); s.n("callBgB", .955, .004); s.put("callIn", "#ffffff");
        if (s.blue) s.at("them", .43, .11, 160); else s.at("them", .45, .13, 250);
        s.bub("me", .38, .11); s.n("callBtn", .99, .001); s.n("callBtnB", .915, .005); s.n("callBtnInk", .30); s.n("callAvatar", .84); s.n("keyBg", .93, .004); s.n("keyText", .30);
        s.put("trayCard", "#ffffff"); s.n("trayBorder", .86, .004); s.n("trayText", .25); s.n("trayDim", .48); s.bub("trayBandT", .50, .14); s.bub("trayBandB", .39, .11);
        s.put("trayBandText", "#ffffff"); s.n("trayLine", .92, .003);
        s.n("fkey", .93, .004); s.n("fkeyText", .32); s.n("status", .47); s.n("switchOff", .80, .004); s.put("knob", "#ffffff");
    }
}
