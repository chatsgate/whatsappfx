package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.daemon.Hub;

import module java.base;

import static chatsgate.whatsappfx.ui.PreviewChats.*;
import static chatsgate.whatsappfx.ui.PreviewData.person;

/** Many made-up chats and one long group with everything a conversation draws, for measuring the lists (PRP 002V). */
public final class ScrollData {

    public static final String LONG = "120363000000000009@g.us";
    static final String[] WORDS = "the train leaves at nine and we meet by the clock tower with the maps a jacket some bread coffee 😀 👍 because it gets cold up there in the evening".split(" ");

    private ScrollData() {}

    public static void add(Hub h, int chats, int messages) throws Exception {
        var r = new Random(7);
        var t = LocalDate.now().atTime(9, 0).atZone(ZoneId.systemDefault()).toEpochSecond() - 40 * 86400;
        for (var i = 0; i < chats; i++) PreviewData.one(h, "1555020" + String.format("%04d", i), "Person " + i, i % 9 == 0 ? 3 : 0, t - i * 600L, words(r, 4 + i % 9), i % 4 == 0);
        PreviewData.chat(h, LONG, "Long trip", 0, t + messages * 900L);
        for (var i = 0; i < messages; i++) {
            var who = i % 3 == 0 ? RAVI : MEERA;
            var mine = i / 2 % 3 == 0;
            var at = t + i * 900L;
            if (i % 12 == 5) photo(h, LONG, "s" + i, mine, who, at, i % 24 == 5 ? words(r, 6) : "");
            else say(h, LONG, "s" + i, mine, who, at, words(r, i % 10 == 0 ? 90 : 3 + r.nextInt(25)), i % 8 == 3 ? quote("s" + (i - 1), MEERA, words(r, 8)) : null);
            if (i % 7 == 0) react(h, LONG, "sr" + i, false, RAVI, at + 5, "s" + i, "👍");
        }
    }

    static String words(Random r, int n) {
        var out = new StringJoiner(" ");
        for (var i = 0; i < n; i++) out.add(WORDS[r.nextInt(WORDS.length)]);
        return out.toString();
    }
}
