package chatsgate.whatsappfx.daemon;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import module java.base;

/**
 * A stand-in for the Go connector, run as a child process by the connector tests: the same NDJSON over stdin and stdout, with commands
 * to misbehave. It writes as the real one does, one line per answer or event, and goes on writing whether anybody reads or not.
 */
public final class FakeConnector {

    static final String PAD = "x".repeat(80);
    static final String CONTACT = "{\"jid\":\"15550100001@s.whatsapp.net\",\"fullName\":\"Asha Rao\",\"pushName\":\"ash\"}";

    public static void main(String[] args) throws IOException {
        var out = new PrintStream(new FileOutputStream(FileDescriptor.out), false, StandardCharsets.UTF_8);
        line(out, "[1,2]"); // a line that is not an object: it must be skipped, not end anything
        line(out, "{\"event\":\"ready\",\"data\":{}}");
        var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String l; (l = in.readLine()) != null; ) {
            var r = JsonParser.parseString(l).getAsJsonObject();
            var id = r.get("id").getAsString();
            var args2 = r.getAsJsonObject("args");
            switch (r.get("cmd").getAsString()) {
                case "burst" -> {
                    var n = args2.get("n").getAsInt();
                    for (var i = 0; i < n; i++) line(out, "{\"event\":\"message\",\"data\":{\"i\":" + i + ",\"pad\":\"" + PAD + "\"}}");
                    answer(out, id);
                }
                case "odd" -> {
                    line(out, "[]");
                    line(out, "not json at all");
                    line(out, "{\"no\":\"id\"}");
                    answer(out, id);
                }
                case "silent" -> { }
                case "hang" -> {
                    // alive, reading nothing and answering nothing: the state the health check is for
                    try { Thread.sleep(Long.MAX_VALUE); } catch (InterruptedException e) { return; }
                }
                // an event, as if WhatsApp had sent it
                case "say" -> { line(out, args2.get("line").getAsString()); answer(out, id); }
                case "contacts" -> line(out, "{\"id\":\"" + id + "\",\"ok\":true,\"result\":[" + CONTACT + "]}");
                case "groups", "resolve" -> line(out, "{\"id\":\"" + id + "\",\"ok\":true,\"result\":[]}");
                default -> {
                    // says back what it was asked, so a test sees which address a command went to
                    var o = new JsonObject();
                    o.addProperty("id", id);
                    o.addProperty("ok", true);
                    var asked = new JsonObject();
                    asked.add("cmd", r.get("cmd"));
                    asked.add("args", args2);
                    o.add("result", asked);
                    line(out, o.toString());
                }
            }
        }
    }

    static void answer(PrintStream out, String id) {
        var o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("ok", true);
        o.add("result", new JsonObject());
        line(out, o.toString());
    }

    static void line(PrintStream out, String s) {
        out.print(s);
        out.print('\n');
        out.flush();
    }

    /** The command that runs this class as a child of the test JVM. */
    static List<String> command() {
        var java = ProcessHandle.current().info().command().orElse("java");
        return List.of(java, "-Xmx32m", "-XX:TieredStopAtLevel=1", "-cp", System.getProperty("java.class.path"), FakeConnector.class.getName());
    }
}
