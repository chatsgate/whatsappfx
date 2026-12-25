package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.*;
import java.util.*;

/** The same invented life for both connectors, as two devices of one person; prints what differs. */
public final class TryBoth {
    static final String ANNA = "19990000002@s.whatsapp.net", GROUP = "120363000000000001";
    static int same, different;
    static String server_ = "";

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:prop,id:'9435',name:'1'}"); // private chats go by the hidden id
            server.tell("{do:group,id:'" + GROUP + "',name:'Test group',members:[anna,us]}");
            var env = Map.of("WA_STANDIN", server.address);
            try (var go = new Lines("go", List.of(System.getProperty("wfx.go"), "--store", dir.resolve("go.db").toString(), "--spool", dir.resolve("spool").toString()), env);
                 var java = new Lines("java", MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("java.db").toString(), "--spool", dir.resolve("spool").toString()), env)) {
                try {
                    System.out.println("go is " + server.link("us", go));
                    System.out.println("java is " + server.link("us", java)); Thread.sleep(1000); // its keys follow the connection
                    live(server, go, java);
                    sends(server, go, java);
                    receipts(server, go, java);
                    asks(go, java);
                    settings(server, go, java);
                    synchronized (server.lines.all) {
                        server.lines.all.stream().filter(line -> line.toString().contains("unanswered") || line.toString().contains("\"error\"") || line.toString().contains("retry")).distinct().limit(25).forEach(line -> server_ += Lines.cut(line.toString()) + "\n");
                    }
                } catch (Throwable error) {
                    System.out.println("STOPPED: " + error + "\n" + java.tail() + server.lines.tail());
                }
            }
        }
        System.out.println(server_ + "same " + same + ", different " + different);
        System.exit(0);
    }

    static void live(StandIn server, Lines go, Lines java) throws Exception {
        var bodies = new LinkedHashMap<String, String>();
        bodies.put("text", "{conversation:'hello <b>&\\u00e9'}");
        bodies.put("extended", "{extendedTextMessage:{text:'see',contextInfo:{stanzaID:'X1',participant:'800000000000001@lid',quotedMessage:{conversation:'before'},isForwarded:true,forwardingScore:2}}}");
        bodies.put("image", "{imageMessage:{mimetype:'image/jpeg',caption:'a picture',fileLength:'12345678901',fileSHA256:'AAEC',mediaKey:'AAEC',directPath:'/v/x',height:4000000000,JPEGThumbnail:'AAEC'}}");
        bodies.put("viewonce", "{viewOnceMessageV2:{message:{imageMessage:{mimetype:'image/jpeg',viewOnce:true}}}}");
        bodies.put("document", "{documentWithCaptionMessage:{message:{documentMessage:{fileName:'a.pdf',title:'A',mimetype:'application/pdf'}}}}");
        bodies.put("edit", "{editedMessage:{message:{protocolMessage:{type:'MESSAGE_EDIT',key:{ID:'A0',fromMe:true},editedMessage:{conversation:'new'},timestampMS:'1766500000123'}}}}");
        bodies.put("reaction", "{reactionMessage:{key:{ID:'A0',fromMe:true,remoteJID:'800000000000001@lid'},text:'\\ud83d\\udc4d'}}");
        bodies.put("ephemeral", "{ephemeralMessage:{message:{extendedTextMessage:{text:'gone soon'}}},messageContextInfo:{messageSecret:'AAECAwQF'}}");
        bodies.put("location", "{locationMessage:{degreesLatitude:1.5,degreesLongitude:-0.25,name:'here'}}");
        for (var body : bodies.entrySet()) {
            for (var chat : List.of("us", GROUP)) {
                var id = (chat.equals("us") ? "P" : "G") + body.getKey();
                server.say("anna", chat, id, "text", body.getValue());
                compare("live " + id, last(go, id), last(java, id));
            }
        }
        server.say("us", "anna", "OWN1", "text", "{conversation:'typed on our phone'}");
        compare("live own", last(go, "OWN1"), last(java, "OWN1"));
    }

    static void sends(StandIn server, Lines go, Lines java) throws Exception {
        var requests = new LinkedHashMap<String, String>();
        requests.put("send.text", "{chat:'%s',text:'sent https://example.com'}");
        requests.put("reply", "{chat:'%s',text:'answer',quoteId:'Ptext',quoteSender:'800000000000002@lid',quoteBody:{conversation:'hello'}}");
        requests.put("react", "{chat:'%s',sender:'800000000000002@lid',id:'Ptext',emoji:'\\u2764'}");
        requests.put("edit", "{chat:'%s',id:'S1',text:'better'}");
        requests.put("delete", "{chat:'%s',id:'S1'}");
        for (var request : requests.entrySet()) {
            for (var chat : List.of(ANNA, GROUP + "@g.us")) {
                var seen = new JsonObject[2];
                var out = new JsonObject[2];
                var at = 0;
                for (var connector : List.of(go, java)) {
                    var from = connector.size();
                    var before = server.lines.size();
                    connector.ok(request.getKey(), request.getValue().formatted(chat));
                    out[at] = connector.await(from, "sent message", line -> line.has("event") && line.get("event").getAsString().equals("message")
                            && line.getAsJsonObject("data").get("source").getAsString().equals("sent")).getAsJsonObject("data");
                    var id = out[at].get("id").getAsString();
                    seen[at++] = withoutSecret(server.lines.await(before, "Anna's phone", line -> line.has("name") && line.get("name").getAsString().equals("anna") && line.get("id").getAsString().equals(id)));
                    // the copy for our other device
                    var other = connector == go ? java : go;
                    var copy = last(other, id);
                    if (!copy.get("fromMe").getAsBoolean() || !copy.get("source").getAsString().equals("live")) throw new AssertionError("the other device got " + copy);
                }
                var name = request.getKey() + " to " + (chat.equals(ANNA) ? "anna" : "group");
                for (var each : out) each.remove("pushName"); // Cobalt knows our own name from the login, whatsmeow later from the settings
                compare(name + ", reported", out[0], out[1]);
                compare(name + ", as Anna got it", seen[0], seen[1]);
            }
        }
    }

    /** What one device changes, the other must report; so each connector's change is read by the other library. */
    static void settings(StandIn server, Lines go, Lines java) throws Exception {
        var key = "{protocolMessage:{type:'APP_STATE_SYNC_KEY_SHARE',appStateSyncKeyShare:{keys:[{keyID:{keyID:'AAEAAAAB'},keyData:{keyData:'" + "QUFB".repeat(10) + "QUE=',"
                + "fingerprint:{rawID:77,currentIndex:0,deviceIndexes:[0]},timestamp:'" + System.currentTimeMillis() + "'}}]}}}";
        server.tell("{do:say,name:'us',chat:'us',id:'KEYS',type:'text',time:1766500000,attrs:{category:'peer',push_priority:'high'},body:" + key + "}");
        Thread.sleep(1000);
        // whatsmeow says nothing about the first version of a collection it reads, so each gets one
        for (var first : List.of("chat.pin {chat:'%s',pinned:false}", "star {chat:'%s',id:'Ptext',fromMe:false,starred:true}", "list.set {chat:'%s',list:'4',on:true}", "contact.save {jid:'%s',name:'Anna'}")) {
            java.ok(first.substring(0, first.indexOf(' ')), first.substring(first.indexOf(' ') + 1).formatted(ANNA));
        }
        Thread.sleep(1500);
        var requests = List.of("chat.pin {chat:'%s',pinned:true} chatstate", "chat.pin {chat:'%s',pinned:false} chatstate", "chat.mark {chat:'%s',read:true} chatstate",
                "chat.mark {chat:'%s',read:false,id:'Ptext',ts:1766500000,sender:'800000000000002@lid'} chatstate", "list.set {chat:'%s',list:'5',on:true} listchat",
                "contact.save {jid:'%s',name:'Anna  Example'} contact");
        for (var request : requests) {
            var cmd = request.substring(0, request.indexOf(' '));
            var event = request.substring(request.lastIndexOf(' ') + 1);
            var args = request.substring(cmd.length() + 1, request.lastIndexOf(' ')).formatted(ANNA);
            var heard = new JsonObject[2];
            var answers = new JsonObject[2];
            var own = new JsonObject[2];
            var i = 0;
            for (var pair : List.of(List.of(java, go), List.of(go, java))) { // first Java acts and Go hears
                var from = pair.get(1).size();
                var mine = pair.get(0).size();
                answers[i] = pair.get(0).ask(cmd, args);
                answers[i].remove("id");
                own[i] = pair.get(0).event(mine, event);
                heard[i++] = pair.get(1).event(from, event);
            }
            compare(request + ", answer", answers[1], answers[0]);
            compare(request + ", heard by the other", heard[0], heard[1]);
            compare(request + ", heard by itself", own[1], own[0]);
        }
    }

    static void asks(Lines go, Lines java) throws Exception {
        var requests = List.of("groups {}", "group.info {jid:'" + GROUP + "@g.us'}", "group.info {jid:'999@g.us'}", "group.info {jid:'" + ANNA + "'}",
                "resolve {jids:['800000000000002@lid','" + ANNA + "','" + GROUP + "@g.us','19990000009@s.whatsapp.net']}", "contact.info {jid:'800000000000002@lid'}",
                "group.members {jid:'" + GROUP + "@g.us',action:'add',jids:['800000000000002@lid']}", "group.members {jid:'" + GROUP + "@g.us',action:'add',numbers:['+19990000002','19990000008']}",
                "group.members {jid:'" + GROUP + "@g.us',action:'add',numbers:['19990000008']}", "group.members {jid:'x',action:'promote'}", "nonsense {}", "contacts {}");
        for (var request : requests) {
            var at = request.indexOf(' ');
            var answers = new JsonObject[2];
            var i = 0;
            for (var connector : List.of(go, java)) {
                answers[i] = connector.ask(request.substring(0, at), request.substring(at + 1));
                if (request.startsWith("contacts")) { // in no order
                    var sorted = new JsonArray();
                    answers[i].getAsJsonArray("result").asList().stream().sorted(Comparator.comparing(each -> each.getAsJsonObject().get("jid").getAsString())).forEach(sorted::add);
                    answers[i].add("result", sorted);
                }
                answers[i++].remove("id");
            }
            compare(request, answers[0], answers[1]);
        }
    }

    /** Whether each connector told WhatsApp that a message arrived; without it the server sends everything again. */
    static void receipts(StandIn server, Lines go, Lines java) throws Exception {
        for (var id : List.of("Ptext", "Gtext", "Pimage", "OWN1")) {
            var kinds = new ArrayList<String>();
            for (var device : List.of(":1@", ":2@")) {
                synchronized (server.lines.all) {
                    kinds.add(server.lines.all.stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("receipt") && line.get("id").getAsString().equals(id)
                            && line.get("from").getAsString().contains(device)).map(line -> line.get("type").getAsString() + " to " + line.get("to").getAsString()).toList().toString());
                }
            }
            System.out.println("receipts of " + id + ": go " + kinds.get(0) + ", java " + kinds.get(1));
        }
    }

    /** The last line with this id, once the connector has been quiet about it for a moment. */
    static JsonObject last(Lines connector, String id) throws Exception {
        connector.await(0, "message " + id, line -> Lines.isMessage(line, id) && !keyOnly(line.getAsJsonObject("data")));
        Thread.sleep(50);
        synchronized (connector.all) {
            return connector.all.stream().filter(line -> Lines.isMessage(line, id)).toList().getLast().getAsJsonObject("data");
        }
    }

    /** Go reports the group key as a message of its own, before the message; Java does not. */
    static boolean keyOnly(JsonObject data) {
        var body = data.getAsJsonObject("body").deepCopy();
        body.remove("messageContextInfo");
        return body.size() == 1 && body.has("senderKeyDistributionMessage");
    }

    /** Cobalt gives group messages a secret, as WhatsApp Web does; whatsmeow does not. */
    static JsonObject withoutSecret(JsonObject seen) {
        if (!seen.has("body")) return seen;
        var body = JsonParser.parseString(seen.get("body").getAsString()).getAsJsonObject();
        body.remove("messageContextInfo");
        seen.addProperty("body", new TreeMap<>(body.asMap()).toString());
        return seen;
    }

    static void compare(String what, JsonObject go, JsonObject java) {
        var a = plain(go);
        var b = plain(java);
        if (a.equals(b)) {
            same++;
            return;
        }
        if (++different <= 15) System.out.println("DIFFERENT " + what + "\n  go   " + Lines.cut(a.toString()) + "\n  java " + Lines.cut(b.toString()));
    }

    /** Without what must differ between two devices: ids, times, the device number, the padding of a phone's own line. */
    static JsonObject plain(JsonObject line) {
        var text = line.toString().replaceAll("(1999000000\\d|80000000000000\\d):\\d+@", "$1:N@").replaceAll("(?i)\"3EB0[0-9A-F]+\"", "\"ID\"")
                .replaceAll("179\\d{7,10}", "0").replaceAll("\\\\\"\\s*([:,])\\s*", "\\\\\"$1");
        return JsonParser.parseString(new Gson().toJson(JsonParser.parseString(text))).getAsJsonObject(); // a null is the same as nothing
    }
}
