package chatsgate.whatsappfx.ui.theme;

import module java.base;

import static chatsgate.whatsappfx.ui.theme.Oklch.ok;

/**
 * The call window's own marks beyond the sketch's roles (talking at once, the refined and changed words, the info pills, the
 * panels of its tool strips), in the blend's neutrals for each theme. The dark ones are the call window's colours as they were.
 */
final class CallTones {

    private CallTones() {}

    static void fill(Map<String, String> r, boolean dark) {
        r.put("cAmber", dark ? "#e3b341" : "#8a5a00");
        r.put("cTeal", dark ? "#5fc9b0" : "#0e7a64");
        r.put("cYou", dark ? "#b89cf5" : "#6a4bc4");
        r.put("cPanel", dark ? grey(.27) : grey(.95));
        r.put("cPanel2", dark ? grey(.32) : grey(.915));
        r.put("cPanelLine", dark ? grey(.40) : grey(.84));
        r.put("cInk2", dark ? ok(.89, .005, Roles.NH) : ok(.32, Roles.DEFAULT_C, Roles.NH));
        r.put("cInk3", dark ? ok(.80, .006, Roles.NH) : ok(.42, Roles.DEFAULT_C, Roles.NH));
        r.put("cInfo", dark ? "#53bdeb" : "#0a6fa8");
        r.put("cInfoInk", dark ? "#9fdcf6" : "#0a5c8a");
        r.put("cMark", dark ? "#ffd279" : "#a86a00");
        r.put("cChanged", dark ? "#a6f0d9" : "#0b7a5a");
    }

    static String grey(double L) { return ok(L, Roles.DEFAULT_C, Roles.NH); }
}
