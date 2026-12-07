package chatsgate.whatsappfx.ui.theme;

import static chatsgate.whatsappfx.ui.theme.Oklch.alpha;

/** The dark half of the sketch's recipe (000Z03, spec dark), role by role. */
final class Dark {

    private Dark() {}

    static void fill(Recipe s) {
        s.n("app", .205); s.n("rail", .155); s.n("side", .205); s.n("head", .285, .008); s.n("headB", .24, .007);
        s.n("chat", .18, .005); s.n("chatB", .15, .005); s.n("line", .285); s.n("hover", .245); s.n("sel", .30, .008);
        s.n("input", .255); s.n("search", .255); s.n("chip", .27); s.own("chipOn", .36, .08); s.own("chipOnText", .92, .09);
        s.n("day", .26); s.n("dayText", .82); s.n("inT", .315); s.n("inB", .28); s.bub("outT", .47, .15); s.bub("outB", .40, .13);
        s.n("text", .97, .002); s.bub("outText", .99, .005); s.n("muted", .77, .008); s.n("timeIn", .77, .008); s.bub("timeOut", .92, .045);
        s.at("tick", .91, .10, 215); s.put("accInk", s.acc()); s.own("onAcc", .20, .04);
        s.n("card", .30, .007); s.n("cardB", .235, .006); s.put("cardLabel", s.acc()); s.n("cardTitle", .97, .003); s.n("cardText", .89, .005);
        s.n("cardDim", .77, .006); s.n("cardStack", .13, .005); s.put("ccBg", alpha(s.acc(), .18)); s.own("ccText", .90, .10); s.put("replyBg", "rgba(0,0,0,0.30)");
        s.put("okBg", "rgba(33,192,99,0.22)"); s.put("okText", "#9ff0c2"); s.put("noBg", "rgba(234,0,56,0.22)"); s.put("noText", "#ffc2ce");
        s.put("locBg", "rgba(227,179,65,0.14)"); s.put("locText", "#f0c860");
        s.n("callBg", .225); s.n("callBgB", .165, .005); s.put("callIn", s.get("inT"));
        if (s.blue) s.at("them", .84, .11, 160); else s.at("them", .84, .10, 235);
        s.bub("me", .93, .06); s.n("callBtn", .40); s.n("callBtnB", .32); s.n("callBtnInk", .97, .002); s.n("callAvatar", .40, .008); s.n("keyBg", .31); s.n("keyText", .92, .003);
        s.n("trayCard", .225); s.n("trayBorder", .33); s.n("trayText", .94, .003); s.n("trayDim", .72); s.bub("trayBandT", .50, .14); s.bub("trayBandB", .39, .11);
        s.put("trayBandText", "#ffffff"); s.n("trayLine", .30);
        s.n("fkey", .29); s.n("fkeyText", .89, .004); s.n("status", .72); s.n("switchOff", .42); s.n("knob", .97, .003);
    }
}
