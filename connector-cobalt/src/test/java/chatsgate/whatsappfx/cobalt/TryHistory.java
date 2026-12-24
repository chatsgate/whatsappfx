package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.nio.file.*;
import java.util.*;

/** The phone hands over the past, at once and on request: both connectors must tell the app the same. Also what each says of itself while linking. */
public final class TryHistory {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            var env = Map.of("WA_STANDIN", server.address);
            try (var go = new Lines("go", List.of(System.getProperty("wfx.go"), "--store", dir.resolve("go.db").toString(), "--spool", dir.resolve("spool").toString()), env);
                 var java = new Lines("java", MainAtStandIn.command(dir, server.certificate, "--store", dir.resolve("java.db").toString(), "--spool", dir.resolve("spool").toString()), env)) {
                try {
                    for (var connector : List.of(go, java)) server.link("us", connector);
                    var asks = server.lines.all.stream().filter(line -> line.has("saw") && line.get("saw").getAsString().equals("asks")).toList();
                    for (var what : List.of("props", "client")) TryBoth.compare("while linking, " + what, said(asks.get(0), what), said(asks.get(1), what));
                    parts(server, go, java);
                    request(server, go, java);
                } catch (Throwable error) {
                    System.out.println("STOPPED: " + error + "\n" + java.tail() + server.lines.tail());
                    TryBoth.different++;
                }
            }
        }
        System.out.println("same " + TryBoth.same + ", different " + TryBoth.different);
        System.exit(0);
    }

    /** What a device says of itself, without what is known to differ: versions, the names of an operating system, two kinds of AI chats. */
    private static JsonObject said(JsonObject from, String name) {
        var said = JsonParser.parseString(from.get(name).getAsString()).getAsJsonObject();
        said.remove("version");
        for (var inner : List.of("userAgent", "historySyncConfig")) if (said.has(inner)) {
            for (var field : List.of("appVersion", "osVersion", "manufacturer", "device", "osBuildNumber", "deviceType", "supportManusHistory", "supportHatchHistory")) said.getAsJsonObject(inner).remove(field);
        }
        return said;
    }

    static void parts(StandIn server, Lines go, Lines java) throws Exception {
        var a = "800000000000002@lid";
        var g = "120363000000000001@g.us";
        // whatsmeow stores the pairs of number and hidden id beside the reading of a part, so in the same part it may not know them yet
        part(server, go, java, "H0", "{syncType:'NON_BLOCKING_DATA',phoneNumberToLidMappings:[{pnJID:'19990000002@s.whatsapp.net',lidJID:'" + a + "'},"
                + "{pnJID:'19990000007@s.whatsapp.net',lidJID:'800000000000007@lid'}]}");
        part(server, go, java, "H1", "{syncType:'INITIAL_BOOTSTRAP',chunkOrder:1,progress:40,conversations:[{ID:'" + a + "',name:'Anna E.',unreadCount:3,pinned:1700000000,muteEndTime:'1893456000',"
                + "markedAsUnread:true,lastMsgTimestamp:'1766400009',endOfHistoryTransfer:true,mediaVisibility:'OFF',tcToken:'AAEC',tcTokenTimestamp:'1766400000',messages:["
                + msg("{remoteJID:'" + a + "',ID:'M1'}", "message:{conversation:'old \\u00e9'},pushName:'Anna'")
                + "," + msg("{remoteJID:'" + a + "',ID:'M2',fromMe:true}", "message:{extendedTextMessage:{text:'ours'}},status:'READ'")
                + "," + msg("{remoteJID:'" + a + "',ID:'M3'}", "message:{imageMessage:{mimetype:'image/jpeg',caption:'pic',fileLength:'77',fileSHA256:'AAEC',directPath:'/v/x'}}")
                + "," + msg("{remoteJID:'" + a + "',ID:'M4'}", "message:{editedMessage:{message:{protocolMessage:{type:'MESSAGE_EDIT',key:{ID:'M0',fromMe:false},editedMessage:{conversation:'new words'}}}}}")
                + "," + msg("{remoteJID:'" + a + "',ID:'M5'}", "message:{ephemeralMessage:{message:{viewOnceMessage:{message:{imageMessage:{mimetype:'image/jpeg'}}}}}}")
                + "," + msg("{remoteJID:'" + a + "',ID:'M6'}", "messageStubType:'E2E_ENCRYPTED'") + "]},"
                + "{ID:'" + g + "',name:'Group',archived:true,readOnly:true,messages:["
                + msg("{remoteJID:'" + g + "',ID:'N1',participant:'" + a + "'}", "message:{conversation:'by key'}")
                + "," + msg("{remoteJID:'" + g + "',ID:'N2'}", "participant:'800000000000007@lid',message:{conversation:'by participant'}")
                + "," + msg("{remoteJID:'" + g + "',ID:'N3',fromMe:true}", "message:{conversation:'our own'},originalSelfAuthorUserJIDString:'800000000000001:0@lid'")
                + "," + msg("{remoteJID:'" + g + "',ID:'N4',fromMe:true}", "message:{conversation:'our own, plain'}")
                + "," + msg("{remoteJID:'" + g + "',ID:'N5'}", "message:{conversation:'by nobody'}") + "]},"
                + "{ID:'19990000007@s.whatsapp.net',messages:[" + msg("{remoteJID:'19990000007@s.whatsapp.net',ID:'K1',fromMe:true}", "message:{conversation:'by number'}") + "]},{ID:'0@s.whatsapp.net'}]}");
        part(server, go, java, "H2", "{syncType:'PUSH_NAME',pushnames:[{ID:'19990000007@s.whatsapp.net',pushname:'Seven'},{ID:'" + a + "',pushname:'Anna'}]}");
        part(server, go, java, "H3", "{syncType:'RECENT',chunkOrder:2,progress:100}");
        var known = contacts(go);
        var ours = contacts(java); // Java lists a person under both addresses, Go under the one it heard of
        ours.keySet().retainAll(known.keySet());
        TryBoth.compare("contacts after it", known, ours);
    }

    private static String msg(String key, String rest) { return "{message:{key:" + key + ",messageTimestamp:'1766400001'," + rest + "},msgOrderID:'1'}"; }

    /** Contacts in the order of their address, those the test talks about. */
    private static JsonObject contacts(Lines connector) throws Exception {
        var found = new TreeMap<String, String>();
        connector.ok("contacts", "{}").getAsJsonArray().forEach(each -> found.put(each.getAsJsonObject().get("jid").getAsString(), new TreeMap<>(each.getAsJsonObject().asMap()).toString()));
        return new Gson().toJsonTree(found).getAsJsonObject();
    }

    static void part(StandIn server, Lines go, Lines java, String id, String history) throws Exception {
        var from = Map.of(go, go.size(), java, java.size());
        server.tell("{do:history,name:us,id:'" + id + "',body:" + history + "}");
        // the end cannot be seen, so a message after it: the lines before that one belong to the part
        for (var connector : List.of(go, java)) connector.await(from.get(connector), "historymeta of " + id, line -> line.has("event") && line.get("event").getAsString().equals("historymeta"));
        Thread.sleep(700);
        var a = lines(go, from.get(go), id);
        var b = lines(java, from.get(java), id);
        for (var i = 0; i < Math.max(a.size(), b.size()); i++) TryBoth.compare(id + " line " + i, i < a.size() ? a.get(i) : new JsonObject(), i < b.size() ? b.get(i) : new JsonObject());
    }

    /** The lines of a part; the message that carried it comes before or among them, so it is compared on its own. */
    private static List<JsonObject> lines(Lines connector, int from, String id) {
        synchronized (connector.all) {
            var all = new ArrayList<>(connector.all.subList(from, connector.all.size()));
            var carrier = all.stream().filter(line -> Lines.isMessage(line, id)).toList();
            all.removeAll(carrier);
            all.addAll(0, carrier);
            // whatsmeow tells a name that came with a message on a thread of its own, so its place is not fixed
            var names = all.stream().filter(line -> line.has("event") && line.get("event").getAsString().equals("contact")).sorted(Comparator.comparing(JsonObject::toString)).toList();
            all.removeAll(names);
            all.addAll(names);
            return all;
        }
    }

    static void request(StandIn server, Lines go, Lines java) throws Exception {
        var asked = new ArrayList<JsonObject>();
        var answers = new ArrayList<JsonObject>();
        for (var connector : List.of(go, java)) {
            var before = server.lines.size();
            var answer = connector.ok("history.request", "{chat:'800000000000002@lid',id:'M1',fromMe:false,ts:1766400001,count:20}").getAsJsonObject();
            var id = answer.get("requestId").getAsString();
            asked.add(server.lines.await(before, "request on the phone", line -> line.has("body") && line.get("id").getAsString().equals(id)));
            answers.add(answer);
        }
        TryBoth.compare("history.request, answer", answers.get(0), answers.get(1));
        TryBoth.compare("history.request, as the phone got it", asked.get(0), asked.get(1));
        part(server, go, java, "H4", "{syncType:'ON_DEMAND',progress:100,conversations:[{ID:'800000000000002@lid',endOfHistoryTransfer:true,messages:["
                + msg("{remoteJID:'800000000000002@lid',ID:'L1'}", "message:{conversation:'older still'}") + "]}]}");

    }
}
