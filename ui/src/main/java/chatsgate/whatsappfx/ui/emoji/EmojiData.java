package chatsgate.whatsappfx.ui.emoji;

import module java.base;

/**
 * The emoji the app knows (PRP 0016, from emoji-data, see EMOJI-LICENSE.txt): where each one's picture is in the sheet, and for
 * the picker the categories in WhatsApp's order with their emoji and names. A text's emoji is found with or without its
 * variation selector (U+FE0F), as senders write both. Read once, on first use.
 */
public final class EmojiData {

    static final String RES = "/chatsgate/whatsappfx/ui/emoji/";
    public static final List<String> CATEGORIES = List.of("Smileys & Emotion", "People & Body", "Animals & Nature", "Food & Drink", "Activities",
            "Travel & Places", "Objects", "Symbols", "Flags");

    static volatile EmojiData loaded;

    final Map<String, int[]> cells = new HashMap<>();
    final Map<String, List<EmojiEntry>> byCategory = new LinkedHashMap<>();
    final List<EmojiEntry> all = new ArrayList<>();

    EmojiData(List<String> lines) {
        for (var c : CATEGORIES) byCategory.put(c, new ArrayList<>());
        for (var line : lines) {
            var f = line.split("\t", -1);
            if (f.length < 6) continue;
            var xy = new int[]{Integer.parseInt(f[1]), Integer.parseInt(f[2])};
            cells.putIfAbsent(key(f[0]), xy);
            var list = byCategory.get(f[3]);
            if (list == null) continue;
            var e = new EmojiEntry().emoji(f[0]).x(xy[0]).y(xy[1]).category(f[3]).names(f[5]);
            list.add(e);
            all.add(e);
        }
    }

    public static EmojiData get() {
        var d = loaded;
        if (d != null) return d;
        synchronized (EmojiData.class) {
            if (loaded == null) {
                try (var in = EmojiData.class.getResourceAsStream(RES + "emoji.tsv")) {
                    loaded = new EmojiData(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
                } catch (Exception e) {
                    chatsgate.whatsappfx.core.Log.warn("emoji: the table did not load: " + e);
                    loaded = new EmojiData(List.of());
                }
            }
            return loaded;
        }
    }

    /** Where this emoji's picture is in the sheet (column, row), or null when it is not one the sheet has. */
    public int[] cell(String emoji) { return cells.get(key(emoji)); }

    public List<EmojiEntry> category(String c) { return byCategory.getOrDefault(c, List.of()); }

    /** Every emoji whose names hold all the words typed, in the picker's order; at most {@code max}. */
    public List<EmojiEntry> search(String query, int max) {
        var words = query.toLowerCase(Locale.ROOT).strip().split("\\s+");
        return all.stream().filter(e -> Arrays.stream(words).allMatch(w -> e.names().contains(w))).limit(max).toList();
    }

    static String key(String s) { return s.replace("️", ""); }
}
