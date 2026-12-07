package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.PcmDirection;
import chatsgate.whatsappfx.daemon.transcribe.LineState;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;

import module java.base;

/**
 * Made-up conversations between Asha and Me for the preview, on the call clock (seconds from the first sound). In a text,
 * {heard|better} is what Deepgram heard and what Groq gave. The state: same (Groq agreed), enh (Groq changed it), wait (Deepgram's
 * final, Groq not yet back), part (still being said), loc (written on this PC), groq (Groq alone).
 */
final class Script {

    static final String DG = "deepgram nova-3", GROQ = "groq whisper-large-v3", LOCAL = "local engine (experimental)";

    private Script() {}

    static String heard(String t) { return t.replaceAll("\\{([^|}]*)\\|([^}]*)}", "$1"); }

    static String better(String t) { return t.replaceAll("\\{([^|}]*)\\|([^}]*)}", "$2"); }

    static TranscriptLine line(String id, char who, double s, double e, String text, String st) {
        var me = who == 'm';
        var l = new TranscriptLine().id(id).channel(me ? PcmDirection.LOCAL : PcmDirection.REMOTE).speaker(me ? "Me" : "Asha")
                .start(s).end(e).original(heard(text)).engine(DG);
        return switch (st) {
            case "same", "enh" -> l.text(better(text)).state(LineState.ENHANCED).enhancer(GROQ);
            case "wait" -> l.text(heard(text)).state(LineState.FINAL);
            case "part" -> l.text(heard(text)).state(LineState.PARTIAL);
            case "loc" -> l.text(better(text)).original(better(text)).state(LineState.FINAL).engine(LOCAL);
            case "groq" -> l.text(better(text)).original(better(text)).state(LineState.FINAL).engine(GROQ);
            default -> throw new IllegalArgumentException(st);
        };
    }

    /** The first minute of the call, as in the sketch; the last two still being spoken at once. */
    static List<TranscriptLine> c1() {
        return List.of(
                line("R1", 'a', 4, 8.5, "Hi, can you hear me now? The line was breaking up earlier.", "same"),
                line("L2", 'm', 9, 12, "Yes, clear now. Did you get the tickets?", "same"),
                line("R3", 'a', 12.5, 21, "Not yet. I was going to book the {eight forty|8:40} train on Friday morning, but the later one gets in too late for lunch.", "enh"),
                line("L4", 'm', 16.5, 20.5, "Wait, Friday doesn't work for me, I have the dentist at ten.", "same"),
                line("R5", 'a', 21.5, 23.5, "Oh. {Than|Then} Saturday?", "enh"),
                line("L6", 'm', 24, 26.5, "Saturday is fine. Same train?", "same"),
                line("R7", 'a', 27, 31.5, "Yes, the {eight forty|8:40}. I'll book two seats and send you the booking.", "enh"),
                line("L8", 'm', 32, 36, "Great. And bring the blue {back|bag}, the one with the wheels.", "enh"),
                line("R9", 'a', 36.5, 39, "Sure, I'll also ask Meera if she wants to come al", "part"),
                line("L10", 'm', 38, 39, "Oh, and ask her about the", "part"));
    }

    /** A few seconds earlier: your last sentence waits for Groq, Asha alone is speaking. */
    static List<TranscriptLine> c1a() {
        var out = new ArrayList<>(c1().subList(0, 7));
        out.add(line("L8", 'm', 32, 36, "Great. And bring the blue back, the one with the wheels.", "wait"));
        out.add(line("R9", 'a', 36.5, 38, "Sure, I'll also ask Meera if", "part"));
        return out;
    }

    /** Ten minutes in. */
    static List<TranscriptLine> c2() {
        String[][] t = {
                {"a", "301", "305", "Meera says she can come, but only if we are back by six.", "same"},
                {"m", "306", "310", "Six is fine. The return train is at {four fifteen|4:15}.", "enh"},
                {"a", "311", "314", "Perfect. Should I pack lunch, or do we eat there?", "same"},
                {"m", "315", "319", "Let's eat there. The place near the station is good.", "same"},
                {"a", "320", "323", "The one with the green door? We went there last year.", "same"},
                {"m", "324", "325.5", "Yes, that one.", "same"},
                {"a", "327", "333", "Okay. Did you send the photos from {Karen's|Kiran's} wedding?", "enh"},
                {"m", "334", "337", "Not yet, I'll send them tonight, all of them.", "same"},
                {"a", "338", "340", "Please do, Mum keeps asking.", "same"},
                {"m", "341", "346", "I know. I'll put them in the family group after dinner.", "same"},
                {"a", "348", "352", "And the parcel from the post office, did you pick it up?", "same"},
                {"m", "353", "356", "Tomorrow. They close at five on weekdays.", "same"}};
        return rows(t, 0);
    }

    /** Four lines that come in while you read further up. */
    static List<TranscriptLine> c2more() {
        String[][] t = {
                {"a", "357", "360", "Then I'll get it on Saturday on the way.", "same"},
                {"m", "361", "363", "That works. Thank you.", "same"},
                {"a", "364", "368", "Oh, and the bakery wants the order by Thursday.", "same"},
                {"m", "369", "371", "I'll call them tomorrow.", "wait"}};
        return rows(t, 40);
    }

    /** The end of the call; the very last line still waits for Groq. */
    static List<TranscriptLine> c3() {
        String[][] t = {
                {"a", "846", "850", "Okay, I'll book the Saturday seats tonight then.", "same"},
                {"m", "851", "853", "Thanks, Asha. Send me the booking.", "same"},
                {"a", "854", "858", "Will do. And don't forget the blue {back|bag}!", "enh"},
                {"m", "859", "861", "I won't. Talk later, bye.", "same"},
                {"a", "861.5", "863", "Bye, take care.", "wait"}};
        return rows(t, 80);
    }

    static List<TranscriptLine> rows(String[][] t, int base) {
        var out = new ArrayList<TranscriptLine>();
        for (var i = 0; i < t.length; i++) {
            var r = t[i];
            out.add(line((r[0].equals("m") ? "L" : "R") + (base + i + 1), r[0].charAt(0), Double.parseDouble(r[1]), Double.parseDouble(r[2]), r[3], r[4]));
        }
        return out;
    }
}
