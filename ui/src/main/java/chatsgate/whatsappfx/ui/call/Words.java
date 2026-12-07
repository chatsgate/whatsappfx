package chatsgate.whatsappfx.ui.call;

import module java.base;

/** Words of a transcript line, compared the way a reader would: case and punctuation do not count. */
final class Words {

    private Words() {}

    static List<String> of(String text) {
        return text == null || text.isBlank() ? List.of() : List.of(text.strip().split("\\s+"));
    }

    static String norm(String word) { return word.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }

    static List<String> normed(String text) { return of(text).stream().map(Words::norm).filter(w -> !w.isEmpty()).toList(); }

    static boolean same(String a, String b) { return normed(a).equals(normed(b)); }

    /** Indexes of the words of {@code after} that are not in {@code before}: what the better text changed. */
    static Set<Integer> changed(String before, String after) {
        var a = of(before).stream().map(Words::norm).toList();
        var b = of(after).stream().map(Words::norm).toList();
        var keep = lcs(a, b);
        var out = new TreeSet<Integer>();
        for (var i = 0; i < b.size(); i++) if (!keep.contains(i) && !b.get(i).isEmpty()) out.add(i);
        return out;
    }

    /** Indexes in {@code b} of a longest common subsequence of the two word lists. */
    static Set<Integer> lcs(List<String> a, List<String> b) {
        var n = a.size();
        var m = b.size();
        var t = new int[n + 1][m + 1];
        for (var i = n - 1; i >= 0; i--)
            for (var j = m - 1; j >= 0; j--)
                t[i][j] = a.get(i).equals(b.get(j)) && !a.get(i).isEmpty() ? t[i + 1][j + 1] + 1 : Math.max(t[i + 1][j], t[i][j + 1]);
        var out = new HashSet<Integer>();
        for (int i = 0, j = 0; i < n && j < m; ) {
            if (a.get(i).equals(b.get(j)) && !a.get(i).isEmpty()) { out.add(j); i++; j++; }
            else if (t[i + 1][j] >= t[i][j + 1]) i++;
            else j++;
        }
        return out;
    }
}
