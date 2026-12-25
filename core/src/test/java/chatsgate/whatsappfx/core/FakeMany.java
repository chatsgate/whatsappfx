package chatsgate.whatsappfx.core;

import com.google.gson.*;

import module java.base;

/** What speaks the lines of connector-cobalt's {@code Many} without WhatsApp: answers every request; "deaf" closes nothing any more; "die" ends it. */
public final class FakeMany {
    public static void inside(InputStream asks, PrintStream says, PrintStream log) throws Exception { run(asks, says); }

    private static void run(InputStream asks, PrintStream out) throws Exception {
        var in = new BufferedReader(new InputStreamReader(asks, StandardCharsets.UTF_8));
        var open = new HashSet<String>();
        var deaf = new HashSet<String>();
        for (String line; (line = in.readLine()) != null; ) {
            var o = JsonParser.parseString(line).getAsJsonObject();
            var n = o.get("number").getAsString();
            var begin = "{\"number\":\"" + n + "\",";
            var cmd = o.has("cmd") ? o.get("cmd").getAsString() : "";
            if (o.has("open")) {
                deaf.remove(n);
                if (!open.add(n)) out.println(begin + "\"closed\":true}");
                out.println(begin + "\"event\":\"ready\",\"data\":{\"key\":" + o.get("key") + ",\"args\":" + o.get("open") + ",\"pid\":" + ProcessHandle.current().pid() + "}}");
            } else if (cmd.equals("die")) throw new IllegalStateException("asked to");
            else if (cmd.equals("deaf")) deaf.add(n);
            else if (o.has("close") || cmd.equals("shutdown")) {
                if (!deaf.contains(n) && open.remove(n)) out.println(begin + "\"closed\":true}");
            } else out.println(begin + "\"id\":" + o.get("id") + ",\"ok\":true,\"result\":{\"text\":\"नमस्ते " + n + "\"}}");
        }
    }
}
