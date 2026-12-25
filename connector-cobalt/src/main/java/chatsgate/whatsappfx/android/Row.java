package chatsgate.whatsappfx.android;

import com.github.auties00.cobalt.store.linked.protobuf.persistent.whatsmeow.SqliteFile;

import module java.base;

/** A row by the names of its columns. A column the backup does not have reads as empty, zero or no. */
final class Row {
    private final SqliteFile file;
    private final String table;
    private final Map<String, Integer> places = new HashMap<>();
    Object[] values;

    Row(SqliteFile file, String table) {
        this.file = file;
        this.table = table;
        var columns = file.columns(table);
        for (var i = 0; i < columns.size(); i++) places.put(columns.get(i), i);
    }

    interface Step { void run() throws IOException; }

    /** Each row in turn, in {@code row}. */
    static void each(Row row, Step step) throws IOException {
        try {
            row.file.each(row.table, values -> {
                row.values = values;
                try {
                    step.run();
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
            });
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
    }

    interface Finder { Row find(long number) throws IOException; }

    /** Looks rows up by a column that is the row's own number; in a database where it is not, all its rows are read once. A table that is not there has none. */
    static Finder finder(SqliteFile file, String table, String by) throws IOException {
        if (!file.has(table)) return _ -> null;
        var row = new Row(file, table);
        if (by.equals(file.numberColumn(table))) {
            return number -> {
                row.values = file.find(table, number);
                return row.values == null ? null : row;
            };
        }
        var all = new HashMap<Long, Object[]>();
        each(row, () -> {
            if (row.number(by) != null) all.putIfAbsent(row.whole(by), row.values);
        });
        return number -> {
            row.values = all.get(number);
            return row.values == null ? null : row;
        };
    }

    private Object get(String column) {
        var place = places.get(column);
        return place == null ? null : values[place];
    }

    Long number(String column) {
        return switch (get(column)) {
            case Long whole -> whole;
            case Double real -> real.longValue();
            case null, default -> null;
        };
    }

    long whole(String column) {
        var number = number(column);
        return number == null ? 0 : number;
    }

    double real(String column) { return get(column) instanceof Number number ? number.doubleValue() : 0; }

    boolean yes(String column) { return whole(column) != 0; }

    String text(String column) {
        return switch (get(column)) {
            case null -> "";
            case byte[] bytes -> new String(bytes, StandardCharsets.UTF_8);
            case Object value -> value.toString();
        };
    }
}
