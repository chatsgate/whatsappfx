package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonObject;

import module java.base;

/**
 * One Java process for all numbers on the Java connector: a second number in it costs a fraction of a second process. To the rest of the app
 * each number still has a {@link Process} of its own, with its own lines, end and exit code. {@code destroy} closes that number alone;
 * {@code destroyForcibly} ends the whole Java, for when it no longer answers: then every number in it exits, and each is started again.
 * The lines are those of {@code Many} in connector-cobalt: each begins with its number.
 */
final class SharedJava {

    private static final String BEGIN = "{\"number\":";
    private static SharedJava now;

    private final Process java;
    private final Writer in;
    private final Map<String, Number> numbers = new HashMap<>(); // guarded by this class's lock
    private boolean ending;

    private SharedJava(List<String> launch) throws IOException {
        java = new ProcessBuilder(launch).start();
        in = new BufferedWriter(new OutputStreamWriter(java.getOutputStream(), StandardCharsets.UTF_8));
        Thread.ofPlatform().daemon().name("wa-java-out").start(this::readOut);
        Thread.ofPlatform().daemon().name("wa-java-err").start(this::readErr);
    }

    /** Opens a number in the Java that runs, or in a new one. {@code args} are the connector's own arguments. */
    static Process open(List<String> launch, String number, List<String> args, String key) throws IOException {
        synchronized (SharedJava.class) {
            if (now == null || now.ending || !now.java.isAlive()) {
                var command = new ArrayList<>(launch);
                command.add("--many");
                now = new SharedJava(command);
            }
            return now.add(number, args, key);
        }
    }

    private Number add(String number, List<String> args, String key) throws IOException {
        var made = new Number(number);
        var before = numbers.put(number, made);
        if (before != null) before.ended(1); // replaced: the Java closes it before it opens this one
        var line = new JsonObject();
        line.addProperty("number", number);
        line.add("open", DaemonClient.GSON.toJsonTree(args));
        if (key != null) line.addProperty("key", key);
        write(line.toString());
        return made;
    }

    private void write(String line) throws IOException {
        synchronized (in) {
            in.write(line);
            in.write('\n');
            in.flush();
        }
    }

    private void readOut() {
        try (var r = java.inputReader(StandardCharsets.UTF_8)) {
            for (String line; (line = r.readLine()) != null; ) {
                try {
                    route(line);
                } catch (Throwable t) {
                    Log.warn("a line of the Java connector was not understood: " + t);
                }
            }
        } catch (IOException e) {
            Log.warn("the Java connector's output closed: " + e.getMessage());
        }
        int code;
        try {
            code = java.waitFor();
        } catch (InterruptedException e) {
            code = 1;
        }
        synchronized (SharedJava.class) {
            ending = true;
            for (var each : numbers.values()) each.ended(code);
            numbers.clear();
        }
    }

    private void route(String line) {
        if (!line.startsWith(BEGIN)) return;
        var to = line.indexOf('"', BEGIN.length() + 1);
        var name = line.substring(BEGIN.length() + 1, to);
        Number number;
        synchronized (SharedJava.class) { number = numbers.get(name); }
        var closed = line.startsWith(",\"closed\":true", to + 1);
        if (number == null || !closed) {
            if (number != null) number.said(line);
            return;
        }
        var error = DaemonClient.GSON.fromJson(line, JsonObject.class).get("error");
        if (error != null) Log.warn("the Java connector could not go on with " + name + ": " + error.getAsString());
        synchronized (SharedJava.class) {
            if (!number.closing && error == null) return; // of the one before, which this one replaced
            numbers.remove(name, number);
            number.ended(error == null ? 0 : 1);
            if (numbers.isEmpty()) end();
        }
    }

    /** Nobody is left in it: it saves and exits by itself. */
    private void end() {
        ending = true;
        try {
            in.close();
        } catch (IOException gone) {
            // it ended already
        }
    }

    private void readErr() {
        try (var r = java.errorReader(StandardCharsets.UTF_8)) {
            for (String line; (line = r.readLine()) != null; ) Log.info("[connector] " + line);
        } catch (IOException gone) {
            // it ended
        }
    }

    /** One number, as a process. */
    private final class Number extends Process {
        private final String name;
        private final BlockingQueue<byte[]> said = new LinkedBlockingQueue<>(); // never full: a number that is not read must not stop the others
        private final CompletableFuture<Integer> end = new CompletableFuture<>();
        private volatile boolean closing;

        private final InputStream out = new InputStream() {
            private byte[] piece = {};
            private int at;

            @Override
            public int read() throws IOException {
                var one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] into, int from, int length) throws IOException {
                if (length == 0) return 0;
                try {
                    if (at == piece.length) {
                        piece = said.take();
                        at = 0;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
                if (piece.length == 0) {
                    said.add(piece); // the end stays the end
                    return -1;
                }
                var some = Math.min(length, piece.length - at);
                System.arraycopy(piece, at, into, from, some);
                at += some;
                return some;
            }

            @Override
            public int available() { return piece.length - at; }
        };

        private final OutputStream asks = new OutputStream() {
            private final ByteArrayOutputStream line = new ByteArrayOutputStream();

            @Override
            public synchronized void write(int b) throws IOException {
                if (b != '\n') {
                    line.write(b);
                    return;
                }
                var text = line.toString(StandardCharsets.UTF_8);
                line.reset();
                if (end.isDone()) throw new IOException("the connector of " + name + " has ended");
                if (text.contains("\"cmd\":\"shutdown\"")) closing = true;
                if (text.startsWith("{")) SharedJava.this.write(BEGIN + '"' + name + "\"," + text.substring(1));
            }
        };

        private Number(String name) { this.name = name; }

        private void said(String line) { said.add((line + '\n').getBytes(StandardCharsets.UTF_8)); }

        private void ended(int code) {
            if (end.complete(code)) said.add(new byte[0]);
        }

        @Override public OutputStream getOutputStream() { return asks; }
        @Override public InputStream getInputStream() { return out; }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); } // the log is the Java's, read once for all
        @Override public boolean isAlive() { return !end.isDone(); }
        @Override public long pid() { return java.pid(); }

        @Override
        public int waitFor() throws InterruptedException {
            try {
                return end.get();
            } catch (ExecutionException never) {
                return 1;
            }
        }

        @Override
        public boolean waitFor(long time, TimeUnit unit) throws InterruptedException {
            try {
                end.get(time, unit);
                return true;
            } catch (TimeoutException e) {
                return false;
            } catch (ExecutionException never) {
                return true;
            }
        }

        @Override
        public int exitValue() {
            if (!end.isDone()) throw new IllegalThreadStateException("the connector of " + name + " is running");
            return end.join();
        }

        /** Closes this number alone. */
        @Override
        public void destroy() {
            if (end.isDone()) return;
            closing = true;
            try {
                SharedJava.this.write(BEGIN + '"' + name + "\",\"close\":true}");
            } catch (IOException gone) {
                // the Java ended, and with it this number
            }
        }

        /** It did not close when asked: the Java no longer answers, so it ends with all its numbers. */
        @Override
        public Process destroyForcibly() {
            if (!end.isDone()) {
                Log.warn("the Java connector did not close " + name + ": ended with all its numbers");
                java.destroyForcibly();
            }
            return this;
        }
    }
}
