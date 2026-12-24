package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Files of messages, forwards and profile pictures. Anna's phone fetches and opens every file it is sent. */
public final class TryMedia {
    private static final String US = "19990000001@s.whatsapp.net", ANNA = "19990000002@s.whatsapp.net", LID = "800000000000002@lid", GROUP = "120363000000000001";
    private static final Set<String> BY_CHANCE = Set.of("mediaKey", "fileEncSHA256", "URL", "directPath", "JPEGThumbnail", "mediaKeyTimestamp", "messageContextInfo");
    private static Path files;

    public static void main(String[] args) throws Exception {
        files = Files.createTempDirectory("files");
        Files.write(files.resolve("picture.png"), picture(640, 320));
        Files.write(files.resolve("small.jpg"), "not really a picture".getBytes());
        Files.writeString(files.resolve("paper.pdf"), "%PDF-1.4 invented");
        Files.writeString(files.resolve("letter.docx"), "PK invented");
        Files.write(files.resolve("note.ogg"), opus(312, 312 + 48000 * 7 / 2));
        Files.write(files.resolve("film.mp4"), new byte[70_000]);
        Files.write(files.resolve("sticker.webp"), "RIFF    WEBP".getBytes());
        Files.write(files.resolve("empty.txt"), new byte[0]);
        try (var big = new java.io.RandomAccessFile(files.resolve("big.mp4").toFile(), "rw")) { big.setLength(17 << 20); }
        var parts = new LinkedHashMap<String, Pair.Life>();
        parts.put("linked", pair -> {
            pair.server.tell("{do:group,id:'" + GROUP + "',name:'Test group',members:[anna,us]}");
            for (var each : pair.both) pair.server.link("us", each);
            pair.server.say("anna", "us", "Q1", "text", "{conversation:'hello'}");
            for (var each : pair.both) each.message("Q1");
        });
        parts.put("fetch", TryMedia::fetch);
        parts.put("ask again", TryMedia::again);
        parts.put("send", TryMedia::send);
        parts.put("forward", TryMedia::forward);
        parts.put("pictures", TryMedia::pictures);
        Pair.run(parts, args);
    }

    private static void fetch(Pair pair) throws Exception {
        for (var kind : List.of("image", "video", "audio", "document", "sticker")) {
            var bytes = (kind + " ".repeat(33) + "bytes").getBytes();
            var body = file(pair, "F" + kind, kind, bytes);
            both(pair, "media.download", "{id:'F" + kind + "',body:" + body + "}");
            for (var each : pair.both) {
                var path = Path.of(each.ok("media.download", "{id:'F" + kind + "',body:" + body + ",out:" + new Gson().toJson(files.resolve(each.name + "-" + kind).toString()) + "}").getAsJsonObject().get("path").getAsString());
                if (!Arrays.equals(Files.readAllBytes(path), bytes)) throw new AssertionError(each.name + " wrote something else: " + path);
            }
        }
        both(pair, "media.download", "{id:'X1',body:{conversation:'no file'}}");
        both(pair, "media.download", "{id:'X2',body:{imageMessage:{mimetype:'image/jpeg'}}}");
        var broken = file(pair, "X3", "image", "whole".getBytes());
        broken.getAsJsonObject("imageMessage").addProperty("fileSHA256", Base64.getEncoder().encodeToString(new byte[32]));
        for (var each : pair.both) System.out.println(each.name + ", another file than announced: " + each.ask("media.download", "{id:'X3',body:" + broken + "}").get("error"));
    }

    private static void again(Pair pair) throws Exception {
        for (var chat : List.of(LID, GROUP + "@g.us")) {
            var id = chat.equals(LID) ? "OLD1" : "OLD2";
            var body = file(pair, id, "image", "it was here".getBytes());
            pair.server.tell("{do:forget,id:'" + id + "',on:true}");
            both(pair, "media.download", "{id:'" + id + "',body:" + body + "}");
            var asked = new ArrayList<JsonObject>();
            for (var each : pair.both) {
                var from = each.size();
                var before = pair.server.lines.size();
                each.ok("media.retry", "{id:'" + id + "',chat:'" + chat + "',sender:'" + LID + "',ts:1766500000,body:" + body + "}");
                asked.add(pair.server.saw(before, "asks for a file"));
                var end = each.await(from, "end of it", line -> line.has("event") && Set.of("mediaready", "mediaretry").contains(line.get("event").getAsString()));
                System.out.println(each.name + " after the phone gave the file: " + end);
                pair.server.tell("{do:forget,id:'" + id + "',on:true}");
            }
            for (var each : asked) each.addProperty("from", "a device");
            // Go does not say whose message it is in a group (002M)
            for (var each : asked) each.addProperty("rmr", each.get("rmr").getAsString().replaceAll(" participant=\"[^\"]*\"", ""));
            TryBoth.compare("asked the phone, " + id, asked.get(0), asked.get(1));
        }
        var body = file(pair, "OLD3", "video", "gone".getBytes());
        pair.server.tell("{do:forget,id:'OLD3',on:false}");
        for (var id : List.of("OLD3", "UNKNOWN")) {
            var ends = new ArrayList<JsonObject>();
            for (var each : pair.both) {
                var from = each.size();
                each.ok("media.retry", "{id:'" + id + "',chat:'" + LID + "',body:" + body + "}");
                ends.add(each.event(from, "mediaretry"));
            }
            TryBoth.compare("the phone does not have it, " + id, ends.get(0), ends.get(1));
        }
    }

    private static void send(Pair pair) throws Exception {
        var wave = Base64.getEncoder().encodeToString(new byte[64]);
        for (var request : List.of("picture.png|caption:'look'", "picture.png|as:'document'", "small.jpg|", "paper.pdf|caption:'read',filename:'Paper one.pdf'", "letter.docx|", "note.ogg|as:'voice',waveform:'" + wave + "'",
                "note.ogg|seconds:9", "film.mp4|caption:'a film'", "sticker.webp|as:'sticker'", "empty.txt|", "picture.png|quoteId:'Q1',quoteSender:'" + LID + "',quoteBody:{conversation:'hello'}",
                "paper.pdf|quoteId:'Q1',quoteSender:'" + LID + "',quoteBody:{nonsense:1}")) {
            var cut = request.indexOf('|');
            var rest = request.substring(cut + 1);
            for (var chat : request.startsWith("picture.png|cap") ? List.of(ANNA, GROUP + "@g.us") : List.of(ANNA)) {
                sent(pair, request + " to " + chat, "send.media", "{chat:'" + chat + "',path:" + path(request.substring(0, cut)) + (rest.isEmpty() ? "" : "," + rest) + "}");
            }
        }
        both(pair, "send.media", "{chat:'" + ANNA + "',path:" + path("big.mp4") + "}");
        both(pair, "send.media", "{chat:'" + ANNA + "',path:" + path("note.ogg") + ",caption:'x'}");
        both(pair, "send.media", "{chat:'" + ANNA + "',path:" + path("paper.pdf") + ",as:'poster'}");
        for (var each : pair.both) System.out.println(each.name + ", no such file: " + each.ask("send.media", "{chat:'" + ANNA + "',path:" + path("none.pdf") + "}").get("error"));
    }

    private static void forward(Pair pair) throws Exception {
        var image = file(pair, "FW1", "image", "a picture of Anna".getBytes());
        image.getAsJsonObject("imageMessage").add("contextInfo", JsonParser.parseString("{stanzaID:'Z',forwardingScore:4,isForwarded:true}"));
        image.getAsJsonObject("imageMessage").addProperty("caption", "from Anna");
        var paper = file(pair, "FW2", "document", "a paper".getBytes());
        for (var request : List.of("body:{conversation:'pass it on'}", "body:{conversation:'our own'},fromMe:true", "body:{extendedTextMessage:{text:'t',contextInfo:{stanzaID:'Z',forwardingScore:1}}}",
                "body:" + image, "body:" + image + ",local:" + path("small.jpg"), "body:" + image + ",path:" + path("small.jpg"), "body:{documentWithCaptionMessage:{message:" + paper + "}}",
                "body:{ephemeralMessage:{message:{locationMessage:{degreesLatitude:1.5,degreesLongitude:2,name:'here'}}}}", "body:{contactMessage:{displayName:'A',vcard:'BEGIN:VCARD'}}")) {
            sent(pair, "forward " + request, "forward", "{chat:'" + ANNA + "'," + request + "}");
        }
        for (var body : List.of("{viewOnceMessageV2:{message:{imageMessage:{mimetype:'image/jpeg'}}}}", "{imageMessage:{viewOnce:true}}", "{liveLocationMessage:{degreesLatitude:1}}", "{pollCreationMessage:{name:'p'}}")) {
            both(pair, "forward", "{chat:'" + ANNA + "',body:" + body + "}");
        }
    }

    private static void pictures(Pair pair) throws Exception {
        both(pair, "profile.picture", "{jid:'" + LID + "'}"); // none
        pair.server.tell("{do:picture,name:'anna',id:'111',body:'" + Base64.getEncoder().encodeToString("face".getBytes()) + "'}");
        both(pair, "profile.picture", "{jid:'" + LID + "'}"); // still believed for a day
        both(pair, "profile.picture", "{jid:'" + LID + "',force:true}");
        both(pair, "profile.picture", "{jid:'" + LID + "'}"); // unchanged
        pair.server.tell("{do:picture,name:'anna',id:'222',body:'" + Base64.getEncoder().encodeToString("new face".getBytes()) + "'}");
        both(pair, "profile.picture", "{jid:'" + LID + "'}");
        pair.server.tell("{do:picture,name:'anna',type:'hidden'}");
        both(pair, "profile.picture", "{jid:'" + LID + "'}");
        both(pair, "profile.picture", "{jid:'" + GROUP + "@g.us'}");
        var asked = new HashMap<String, Integer>();
        for (var each : pair.both) try (var list = Files.list(Path.of(pair.go == each ? pair.folder + "/go/avatars" : pair.folder + "/java/avatars"))) { asked.put(each.name, (int) list.count()); }
        System.out.println("files kept: " + asked);
    }

    // ----

    private static JsonObject file(Pair pair, String id, String kind, byte[] bytes) throws Exception {
        var part = pair.server.tell("{do:file,id:'" + id + "',type:'" + kind + "',body:'" + Base64.getEncoder().encodeToString(bytes) + "'}").getAsJsonObject();
        part.addProperty("mimetype", "application/octet-stream");
        var body = new JsonObject();
        body.add(kind + "Message", part);
        return body;
    }

    private static String path(String name) { return new Gson().toJson(files.resolve(name).toString()); }

    private static void both(Pair pair, String cmd, String args) throws Exception {
        var answers = new ArrayList<JsonObject>();
        for (var each : pair.both) {
            var answer = each.ask(cmd, args);
            answer.remove("id");
            answers.add(place(answer));
        }
        TryBoth.compare(cmd + " " + args.substring(0, Math.min(90, args.length())), answers.get(0), answers.get(1));
    }

    private static JsonObject place(JsonObject answer) { return JsonParser.parseString(answer.toString().replaceAll("\\\\\\\\(go|java)\\\\\\\\", "/ours/")).getAsJsonObject(); }

    /** What each answers, tells the app, and what Anna's phone gets and can open. */
    private static void sent(Pair pair, String what, String cmd, String args) throws Exception {
        var answers = new ArrayList<JsonObject>();
        var told = new ArrayList<JsonObject>();
        var got = new ArrayList<JsonObject>();
        for (var each : pair.both) {
            var from = each.size();
            var before = pair.server.lines.size();
            answers.add(each.ok(cmd, args).getAsJsonObject());
            var event = each.await(from, "sent message", line -> line.has("event") && line.get("event").getAsString().equals("message") && line.getAsJsonObject("data").get("source").getAsString().equals("sent")).getAsJsonObject("data");
            var id = event.get("id").getAsString();
            event.remove("pushName");
            told.add(event);
            var phone = pair.server.lines.await(before, "Anna's phone", line -> line.has("name") && line.get("name").getAsString().equals("anna") && line.get("id").getAsString().equals(id));
            phone.add("body", JsonParser.parseString(phone.get("body").getAsString()));
            if (phone.getAsJsonObject("body").has("locationMessage")) for (var mark : List.of("type", "mediatype")) phone.remove(mark); // Cobalt marks a place as media, as WhatsApp Web does
            got.add(phone);
        }
        for (var pairOf : Map.of("answer", answers, "told", told, "Anna", got).entrySet()) TryBoth.compare(what + ", " + pairOf.getKey(), plain(pairOf.getValue().get(0)), plain(pairOf.getValue().get(1)));
    }

    private static JsonObject plain(JsonObject from) {
        var copy = new JsonObject();
        from.entrySet().forEach(each -> {
            var value = each.getValue();
            if (each.getKey().equals("messageContextInfo")) return;
            copy.add(each.getKey(), BY_CHANCE.contains(each.getKey()) ? new JsonPrimitive("something") : value.isJsonObject() ? plain(value.getAsJsonObject()) : value);
        });
        return copy;
    }

    private static byte[] picture(int w, int h) throws Exception {
        var out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private static byte[] opus(int skip, long end) {
        var head = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".getBytes()).put((byte) 1).put((byte) 1).putShort((short) skip).putInt(16000).putShort((short) 0).put((byte) 0).array();
        var out = new ByteArrayOutputStream();
        out.writeBytes(page(2, 0, head));
        out.writeBytes(page(4, end, "\u00fcOggS\u0007 sound that spells it".getBytes(StandardCharsets.ISO_8859_1)));
        return out.toByteArray();
    }

    private static byte[] page(int flags, long granule, byte[] packet) {
        return ByteBuffer.allocate(28 + packet.length).order(ByteOrder.LITTLE_ENDIAN).put("OggS".getBytes()).put((byte) 0).put((byte) flags).putLong(granule).put(new byte[12]).put((byte) 1).put((byte) packet.length).put(packet).array();
    }
}
