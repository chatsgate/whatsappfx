package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Several numbers in one Java. Each line of the app begins with the number it is for: {@code {"number":"a","open":[arguments],"key":"..."}} opens one,
 * {@code {"number":"a","close":true}} closes it, anything else is a request to it as ever. Its answers and events begin with it too, and the last one
 * says {@code closed}. One number never waits for another. The program ends with the app's lines, after every number is saved.
 */
final class Many {
    private static final String END = "";
    private final Map<String, One> open = new HashMap<>(); // of the reading thread alone

    private record One(BlockingQueue<String> lines, Thread thread) {}

    void run(BufferedReader in) throws Exception {
        for (String line; (line = in.readLine()) != null; ) {
            try {
                take(JsonParser.parseString(line).getAsJsonObject(), line);
            } catch (RuntimeException error) {
                Out.log("bad line: " + error.getMessage()); // not the line: it can hold a key
            }
        }
        open.values().forEach(one -> one.lines.add(END));
        for (var one : open.values()) one.thread.join();
    }

    private void take(JsonObject request, String line) {
        var number = request.get("number").getAsString();
        var one = open.get(number);
        if (request.has("open")) {
            if (one != null) one.lines.add(END);
            var args = request.getAsJsonArray("open").asList().stream().map(JsonElement::getAsString).toList();
            var lines = new LinkedBlockingQueue<String>();
            open.put(number, new One(lines, Thread.ofVirtual().name("number-" + number).start(() -> {
                if (one != null) { // opened again: only after the one before is saved; the other numbers do not wait for that
                    try {
                        one.thread.join();
                    } catch (InterruptedException never) {
                        return;
                    }
                }
                serve(number, args, request.has("key") ? request.get("key").getAsString() : null, lines);
            })));
        } else if (one != null) {
            one.lines.add(request.has("close") ? END : line);
        }
    }

    private static void serve(String number, List<String> args, String key, BlockingQueue<String> lines) {
        var out = new Out(number);
        String failed = null;
        try {
            Main.serve(out, Main.options(args), key, new Main.Lines() {
                @Override
                public String next() throws InterruptedException {
                    var line = lines.take();
                    return line.equals(END) ? null : line;
                }

                @Override
                public boolean ending() { return lines.contains(END); }
            });
        } catch (Throwable error) {
            Out.log("number " + number + ": " + error);
            failed = String.valueOf(error.getMessage());
        }
        out.closed(failed);
    }
}
