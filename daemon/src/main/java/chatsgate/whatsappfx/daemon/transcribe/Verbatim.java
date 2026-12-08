package chatsgate.whatsappfx.daemon.transcribe;

import module java.base;

/**
 * Whether the second pass still says what the live engine heard. Whisper likes to tidy grammar and sometimes invents; the live text
 * is literal. They are compared word by word (case and punctuation aside, English number words as digits): 1 - edits / longer length.
 */
final class Verbatim {

    static final double CLOSE = 0.8;
    static final List<String> ONES = List.of("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ")),
            TENS = List.of("twenty thirty forty fifty sixty seventy eighty ninety".split(" "));

    private Verbatim() {}

    static boolean close(String live, String second) { return similarity(live, second) >= CLOSE; }

    static double similarity(String a, String b) {
        var x = words(a);
        var y = words(b);
        if (x.isEmpty() || y.isEmpty()) return 0;
        var row = IntStream.rangeClosed(0, y.size()).toArray();
        for (var i = 1; i <= x.size(); i++) {
            var diagonal = row[0];
            row[0] = i;
            for (var j = 1; j <= y.size(); j++) {
                var up = row[j];
                row[j] = Math.min(Math.min(up, row[j - 1]) + 1, diagonal + (x.get(i - 1).equals(y.get(j - 1)) ? 0 : 1));
                diagonal = up;
            }
        }
        return 1 - (double) row[y.size()] / Math.max(x.size(), y.size());
    }

    /** Lower case, no punctuation; numbers said in words or in pieces become one run of digits. */
    static List<String> words(String s) {
        if (s == null) return List.of();
        var plain = s.toLowerCase(Locale.ROOT).replaceAll("['’]", "").replaceAll("(?<=\\d),(?=\\d{3})", "");
        var raw = Arrays.stream(plain.split("[^\\p{L}\\p{M}\\p{N}]+")).filter(w -> !w.isEmpty()).toList();
        var out = new ArrayList<String>();
        var digits = new StringBuilder();
        long value = -1, high = 0;
        var last = 100L; // the size of the last number word: a smaller one adds to it ("twenty five"), else a new number starts
        for (var w : raw) {
            long n = ONES.contains(w) ? ONES.indexOf(w) : TENS.contains(w) ? 20 + 10 * TENS.indexOf(w) : -1;
            if (n >= 0) {
                var adds = value >= 0 && (last >= 100 && n < 100 || last >= 20 && last < 100 && n > 0 && n < 10);
                if (adds) value += n;
                else {
                    if (value >= 0) digits.append(high + value);
                    high = 0;
                    value = n;
                }
                last = n;
            } else if (value >= 0 && (w.equals("hundred") || w.equals("thousand"))) {
                last = w.equals("hundred") ? 100 : 1000;
                if (last == 100) value *= 100;
                else {
                    high += value * 1000;
                    value = 0;
                }
            } else {
                if (value >= 0) digits.append(high + value);
                high = 0;
                value = -1;
                if (w.chars().allMatch(Character::isDigit)) digits.append(w);
                else {
                    if (!digits.isEmpty()) out.add(digits.toString());
                    digits.setLength(0);
                    out.add(w);
                }
            }
        }
        if (value >= 0) digits.append(high + value);
        if (!digits.isEmpty()) out.add(digits.toString());
        return out;
    }
}
