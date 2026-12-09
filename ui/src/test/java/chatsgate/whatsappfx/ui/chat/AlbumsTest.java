package chatsgate.whatsappfx.ui.chat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class AlbumsTest {

    static final long T = 1_700_000_000L;

    static Msg photo(String id, long after, String album) {
        return new Msg().id(id).sender("a").ts(T + after).text("").albumId(album).pic(new Pic().kind("image").id(id));
    }

    static List<String> shape(List<Msg> rows) {
        return rows.stream().map(m -> m.album().isEmpty() ? m.id() : m.album().stream().map(Msg::id).toList().toString()).toList();
    }

    @Test
    void aNamedAlbumIsOneRowFromTwo() {
        var rows = Albums.group(List.of(photo("1", 0, "x"), photo("2", 1, "x"), photo("3", 2, "y"), photo("4", 3, null)));
        assertEquals(List.of("[1, 2]", "3", "4"), shape(rows));
    }

    @Test
    void withoutANameItTakesFourWithoutCaptionsCloseTogether() {
        var three = List.of(photo("1", 0, null), photo("2", 5, null), photo("3", 10, null));
        assertEquals(List.of("1", "2", "3"), shape(Albums.group(three)));
        var four = new ArrayList<>(three);
        four.add(photo("4", 15, null));
        assertEquals(List.of("[1, 2, 3, 4]"), shape(Albums.group(four)));
        four.set(3, photo("4", 200, null));
        assertEquals(4, Albums.group(four).size());
        four.set(3, photo("4", 15, null).text("look"));
        assertEquals(4, Albums.group(four).size());
    }

    @Test
    void anotherSenderOrATextBreaksIt() {
        var rows = Albums.group(List.of(photo("1", 0, "x"), photo("2", 1, "x").sender("b"), new Msg().id("t").sender("b").ts(T + 2).text("hi"), photo("3", 3, "x").sender("b")));
        assertEquals(List.of("1", "2", "t", "3"), shape(rows));
    }

    @Test
    void groupingAgainAndCopyingKeepEveryMember() {
        var rows = Albums.group(List.of(photo("1", 0, "x"), photo("2", 1, "x"), photo("3", 2, "x")));
        var laid = Times.layout(rows);
        assertEquals(List.of("[1, 2, 3]"), shape(laid));
        assertEquals(laid, Times.layout(laid));
        assertEquals(List.of("[1, 2, 3]"), shape(List.of(laid.getFirst().copy())));
        assertEquals(List.of("1", "2", "3"), shape(Albums.flat(laid)));
        assertEquals(0, Albums.rowOf(laid, "3"));
    }

    @Test
    void oneCaptionShowsUnderTheAlbum() {
        var rows = Albums.group(List.of(photo("1", 0, "x"), photo("2", 1, "x").text("the hall")));
        assertEquals("the hall", rows.getFirst().text());
    }

    @Test
    void theAlbumIsNamedInTheMessageBody() {
        var body = JsonParser.parseString("{\"imageMessage\":{},\"messageContextInfo\":{\"messageAssociation\":{\"associationType\":\"MEDIA_ALBUM\",\"parentMessageKey\":{\"ID\":\"P1\"}}}}").getAsJsonObject();
        assertEquals("P1", Albums.idOf(body));
        assertNull(Albums.idOf(JsonParser.parseString("{\"imageMessage\":{}}").getAsJsonObject()));
        assertNull(Albums.idOf(null));
    }
}
