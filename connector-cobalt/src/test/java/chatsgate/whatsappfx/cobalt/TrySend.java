package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.util.*;

/**
 * What WhatsApp itself sees of a message we send: to whom it is addressed, which tokens come with it, and what was asked for it before.
 * An address that does not fit is what WhatsApp answers with error 479.
 */
public final class TrySend {
    private static final String TOKEN = "AQIDBAUGBwg=", SALT = "EREREREREREREREREREREREREREREREREREREREREREREREREREREQ==";

    public static void main(String[] args) throws Exception {
        var parts = new LinkedHashMap<String, Pair.Life>();
        parts.put("link", pair -> {
            for (var i = 3; i < 9; i++) pair.server.person("p" + i, "1999000000" + i, "80000000000000" + i, "P" + i);
            pair.server.tell("{do:prop,id:'9435',name:'1'}");
            pair.server.tell("{do:group,id:'" + TryBoth.GROUP + "',name:'Test group',members:[anna,us]}");
            for (var connector : pair.both) pair.server.link("us", connector);
            pair.server.tell("{do:slow,time:1}"); // it tells each question then
        });
        parts.put("a number never heard of", pair -> send(pair, "19990000003@s.whatsapp.net"));
        parts.put("the same again", pair -> again(pair, "19990000003@s.whatsapp.net"));
        parts.put("after the history", pair -> {
            var now = System.currentTimeMillis() / 1000;
            pair.server.tell("{do:history,name:us,id:'H1',body:{syncType:'INITIAL_BOOTSTRAP',progress:100,nctSalt:'" + SALT + "',phoneNumberToLidMappings:[{pnJID:'19990000004@s.whatsapp.net',lidJID:'800000000000004@lid'},"
                    + "{pnJID:'19990000005@s.whatsapp.net',lidJID:'800000000000005@lid'}],conversations:[{ID:'800000000000004@lid',pnJID:'19990000004@s.whatsapp.net',tcToken:'" + TOKEN + "',tcTokenTimestamp:'" + now + "'},"
                    + "{ID:'800000000000005@lid',pnJID:'19990000005@s.whatsapp.net'}]}}");
            Thread.sleep(1500);
        });
        parts.put("with a token", pair -> send(pair, "19990000004@s.whatsapp.net"));
        parts.put("with a token, by hidden id", pair -> again(pair, "800000000000004@lid"));
        parts.put("without a token", pair -> send(pair, "19990000005@s.whatsapp.net"));
        parts.put("a new number, salt known", pair -> send(pair, "19990000006@s.whatsapp.net"));
        parts.put("someone who wrote to us", pair -> {
            pair.server.say("anna", "us", "A1", "text", "{conversation:'hello'}");
            for (var connector : pair.both) connector.message("A1");
            send(pair, "800000000000002@lid");
        });
        parts.put("a group", pair -> send(pair, TryBoth.GROUP + "@g.us"));
        Pair.run(parts, args);
    }

    /** Nothing has to be asked for the second message to a person. */
    private static void again(Pair pair, String chat) throws Exception {
        var asked = send(pair, chat);
        TryBoth.compare("asked for " + chat, asked.get(0), asked.get(1));
    }

    private static List<JsonObject> send(Pair pair, String chat) throws Exception {
        var seen = new ArrayList<JsonObject>();
        var asked = new ArrayList<JsonObject>();
        for (var connector : pair.both) {
            var lines = pair.server.lines;
            Thread.sleep(300);
            var from = lines.size();
            var id = connector.ok("send.text", "{chat:'" + chat + "',text:'words'}").getAsJsonObject().get("id").getAsString();
            var stanza = lines.await(from, "stanza", line -> line.has("saw") && line.get("saw").getAsString().equals("stanza") && line.get("id").getAsString().equals(id)).deepCopy();
            stanza.remove("from");
            seen.add(tidy(stanza));
            Thread.sleep(400);
            var questions = new JsonArray();
            synchronized (lines.all) {
                lines.all.subList(from, lines.all.size()).stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("asked")).forEach(line -> questions.add(line.get("what").getAsString()));
            }
            var all = new JsonObject();
            all.add("asked", questions);
            asked.add(all);
        }
        TryBoth.compare("stanza to " + chat, seen.get(0), seen.get(1));
        // for a first message Cobalt also asks for the identity key on its own, as WhatsApp Web does
        System.out.println("  asked: go " + asked.get(0).get("asked") + ", java " + asked.get(1).get("asked"));
        return asked;
    }

    /** The other device of ours is another one for each; the hash over the devices differs with it; a new session or not is chance. */
    private static JsonObject tidy(JsonObject stanza) {
        var text = stanza.toString().replaceAll("(1999000000\\d|80000000000000\\d):[12]@", "$1:N@").replaceAll("\"phash\":\"[^\"]*\"", "\"phash\":\"H\"").replaceAll("\"(pk)?msg\"", "\"msg\"").replace("\"decrypt-fail\":\"hide\",", ""); // written on group keys by WhatsApp Web and Cobalt
        var plain = JsonParser.parseString(text).getAsJsonObject();
        var parts = new JsonArray();
        for (var part : plain.getAsJsonArray("parts")) {
            var tag = part.getAsJsonObject().get("tag").getAsString();
            // WhatsApp Web sends this proof of the text, and so does Cobalt; whatsmeow only when it is asked to
            if (tag.equals("reporting")) continue;
            if (tag.equals("participants")) {
                var sorted = new JsonArray();
                part.getAsJsonObject().getAsJsonArray("parts").asList().stream().sorted(Comparator.comparing(JsonElement::toString)).forEach(sorted::add);
                part.getAsJsonObject().add("parts", sorted);
            }
            parts.add(part);
        }
        plain.add("parts", parts);
        return plain;
    }
}
