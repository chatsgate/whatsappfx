package chatsgate.whatsappfx.core;

import com.google.gson.*;

import module java.base;

/** A child that speaks the lines of connector-cobalt's {@code Many} without WhatsApp: answers every request; "deaf" closes nothing any more; "die" ends it. */
public final class FakeMany {
    public static void main(String[] args) throws Exception { run(System.in, new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8)); }

    public static void inside(InputStream asks, PrintStream says, PrintStream log) throws Exception { run(asks, says); }

    private static void run(InputStream asks, PrintStream out) throws Exception {
        var in = new BufferedReader(new InputStreamReader(asks, StandardCharsets.UTF_8));
        var open = new HashSet<String>();
        var deaf = false;
        for (String line; (line = in.readLine()) != null; ) {
            var o = JsonParser.parseString(line).getAsJsonObject();
            var n = o.get("number").getAsString();
            var begin = "{\"number\":\"" + n + "\",";
            var cmd = o.has("cmd") ? o.get("cmd").getAsString() : "";
            if (o.has("open")) {
                if (!open.add(n)) out.println(begin + "\"closed\":true}");
                out.println(begin + "\"event\":\"ready\",\"data\":{\"key\":" + o.get("key") + ",\"args\":" + o.get("open") + ",\"pid\":" + ProcessHandle.current().pid() + "}}");
            } else if (cmd.equals("die")) System.exit(7);
            else if (cmd.equals("deaf")) deaf = true;
            else if (o.has("close") || cmd.equals("shutdown")) {
                if (!deaf && open.remove(n)) out.println(begin + "\"closed\":true}");
            } else out.println(begin + "\"id\":" + o.get("id") + ",\"ok\":true,\"result\":{\"text\":\"नमस्ते " + n + "\"}}");
        }
    }
}
