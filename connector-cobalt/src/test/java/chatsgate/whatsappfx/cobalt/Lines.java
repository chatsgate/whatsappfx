package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;

/** A child process that speaks lines of JSON: the stand-in, or a connector. Every line it writes is kept, in order. */
final class Lines implements AutoCloseable {
    static final long WAIT_S = Long.getLong("wait", 8);

    final String name;
    final Process process;
    final Writer in;
    final List<JsonObject> all = new ArrayList<>();
    final StringBuffer log = new StringBuffer();
    int ids;

    Lines(String name, List<String> command, Map<String, String> env) throws IOException {
        this.name = name;
        shared = SHARE && command.contains(MainAtStandIn.class.getName()) && !command.contains("--many");
        process = shared ? share(command, env) : start(command, env);
        in = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        Thread.ofVirtual().start(() -> read(process.getInputStream(), this::take));
        Thread.ofVirtual().start(() -> read(process.getErrorStream(), line -> log.append(line).append('\n')));
    }

    /** Every connector on Java in this very process, as the app does it and with its own code (SharedJava): for one stand-in at a time. */
    private static final boolean SHARE = Boolean.getBoolean("share");
    private static int numbers;
    private final boolean shared;

    private static Process start(List<String> command, Map<String, String> env) throws IOException {
        var builder = new ProcessBuilder(command);
        builder.environment().putAll(env);
        return builder.start();
    }

    private static synchronized Process share(List<String> command, Map<String, String> env) throws IOException {
        var main = command.indexOf(MainAtStandIn.class.getName());
        for (var word : command.subList(1, main)) if (word.startsWith("-D")) System.setProperty(word.substring(2, word.indexOf('=')), word.substring(word.indexOf('=') + 1));
        env.forEach(System::setProperty);
        try {
            var core = "chatsgate.whatsappfx.core.";
            var kind = Class.forName(core + "InsideJava$Work");
            var work = Class.forName(core + "InsideJava").getDeclaredField("work");
            work.setAccessible(true);
            work.set(null, java.lang.reflect.Proxy.newProxyInstance(kind.getClassLoader(), new Class<?>[]{kind}, (_, _, given) -> {
                MainAtStandIn.inside((InputStream) given[0], (PrintStream) given[1], (PrintStream) given[2]);
                return null;
            }));
            var open = Class.forName(core + "SharedJava").getDeclaredMethod("open", String.class, List.class, String.class);
            open.setAccessible(true);
            return (Process) open.invoke(null, "n" + ++numbers, command.subList(main + 1, command.size()), env.get("WHATSAPPFX_DB_KEY"));
        } catch (ReflectiveOperationException error) {
            throw new IOException(error);
        }
    }

    static void read(InputStream from, java.util.function.Consumer<String> to) {
        try (var lines = new BufferedReader(new InputStreamReader(from, StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null; ) to.accept(line);
        } catch (IOException ended) {
            // the process is gone
        }
    }

    void take(String line) {
        synchronized (all) {
            try {
                var read = JsonParser.parseString(line).getAsJsonObject();
                if (shared) read.remove("number"); // whose it is, for SharedJava alone
                all.add(read);
            } catch (RuntimeException notJson) {
                log.append("not JSON on stdout: ").append(line).append('\n');
            }
            all.notifyAll();
        }
    }

    void write(JsonObject line) throws IOException {
        in.write(line + "\n");
        in.flush();
    }

    /** Waits for the first line from position {@code from} on that fits. */
    JsonObject await(int from, String what, Predicate<JsonObject> fits) throws Exception {
        var end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_S);
        synchronized (all) {
            for (var at = from; ; at++) {
                while (at >= all.size()) {
                    var left = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime());
                    if (left <= 0 || !process.isAlive() && at >= all.size()) {
                        throw new AssertionError(name + ": no " + what + "\n" + stuck() + tail());
                    }
                    all.wait(Math.min(left, 200));
                }
                if (fits.test(all.get(at))) return all.get(at);
            }
        }
    }

    /** Where a Java connector stands when it does not answer. */
    String stuck() {
        if (!name.equals("java") || !process.isAlive()) return "";
        try {
            var file = java.nio.file.Files.createTempFile("threads", ".txt");
            new ProcessBuilder("jcmd", String.valueOf(process.pid()), "Thread.dump_to_file", "-overwrite", file.toString()).start().waitFor(8, TimeUnit.SECONDS);
            var threads = java.nio.file.Files.readString(file).split("\n\\s*\n");
            java.nio.file.Files.delete(file);
            return "--- its threads\n" + String.join("\n", Arrays.stream(threads).filter(thread -> thread.contains("cobalt")).map(thread -> thread.lines().limit(26).collect(java.util.stream.Collectors.joining("\n"))).toList()) + "\n";
        } catch (Exception error) {
            return "no thread dump: " + error + "\n";
        }
    }

    String tail() {
        synchronized (all) {
            var text = new StringBuilder("--- last lines of " + name + "\n");
            all.subList(Math.max(0, all.size() - 12), all.size()).forEach(line -> text.append(cut(line.toString())).append('\n'));
            var errors = log.toString();
            try { java.nio.file.Files.writeString(java.nio.file.Path.of("log-" + name + ".txt"), log); } catch (IOException ignored) { }
            return text + "--- its log\n" + errors.substring(Math.max(0, errors.length() - 3000));
        }
    }

    static String cut(String line) { return line.length() > 600 ? line.substring(0, 600) + "..." : line; }

    int size() { synchronized (all) { return all.size(); } }

    /** A connector's command; the answer comes back whole, also a refusal. */
    JsonObject ask(String cmd, String args) throws Exception {
        var id = String.valueOf(++ids);
        var request = new JsonObject();
        request.addProperty("id", id);
        request.addProperty("cmd", cmd);
        request.add("args", JsonParser.parseString(args));
        var from = size();
        write(request);
        return await(from, "answer to " + cmd, line -> line.has("id") && line.get("id").getAsString().equals(id));
    }

    JsonElement ok(String cmd, String args) throws Exception {
        var answer = ask(cmd, args);
        if (!answer.get("ok").getAsBoolean()) throw new AssertionError(name + ": " + cmd + " refused: " + answer.get("error") + "\n" + tail());
        return answer.get("result");
    }

    JsonObject event(int from, String event) throws Exception {
        return await(from, "event " + event, line -> line.has("event") && line.get("event").getAsString().equals(event)).getAsJsonObject("data");
    }

    JsonObject message(String id) throws Exception {
        return await(0, "message " + id, line -> isMessage(line, id)).getAsJsonObject("data");
    }

    static boolean isMessage(JsonObject line, String id) {
        return line.has("event") && line.get("event").getAsString().equals("message") && line.getAsJsonObject("data").get("id").getAsString().equals(id);
    }

    @Override
    public void close() throws Exception {
        in.close();
        if (shared) process.destroy(); // closes this number alone; the end of its lines is not the end of the Java's
        if (!process.waitFor(Long.getLong("bye", 3), TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
        java.nio.file.Files.writeString(java.nio.file.Path.of("log-" + name + ".txt"), log);
    }
}
