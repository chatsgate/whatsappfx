package chatsgate.whatsappfx.core;

import module java.base;

/**
 * The Java connector in the app's own JVM (owner, 2026-12-25: a process of its own was needed for Go alone). To {@link SharedJava} it looks like the
 * process it would else start. It has a class loader of its own, because it and the app bring different versions of the same libraries. It is started
 * once and stays: it cannot be ended by force, so a number that does not close is waited for before it is opened again.
 */
final class InsideJava extends Process {
    private final BytePipe asks = new BytePipe(), says = new BytePipe(), log = new BytePipe();
    private final CompletableFuture<Integer> end = new CompletableFuture<>();

    /** {@code launch} is the command of the process: from it come the class path, the properties and the main class. */
    InsideJava(List<String> launch) throws IOException {
        var words = new ArrayList<String>();
        for (var word : launch.subList(1, launch.size())) {
            if (word.startsWith("@")) words.addAll(words(Files.readString(Path.of(word.substring(1)))));
            else words.add(word);
        }
        var at = Math.max(words.indexOf("-cp"), words.indexOf("-classpath"));
        if (at < 0 || at + 2 >= words.size()) throw new IOException("no class path in the command of the Java connector");
        for (var word : words.subList(0, at)) if (word.startsWith("-D")) {
            var is = word.indexOf('=');
            System.setProperty(is < 0 ? word.substring(2) : word.substring(2, is), is < 0 ? "" : word.substring(is + 1));
        }
        var jars = new ArrayList<URL>();
        for (var each : words.get(at + 1).split(Pattern.quote(File.pathSeparator))) jars.add(Path.of(each).toUri().toURL());
        var loader = new URLClassLoader("cobalt", jars.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
        var main = words.get(at + 2);
        var thread = Thread.ofPlatform().daemon().name("cobalt").unstarted(() -> {
            var code = 1;
            try {
                loader.loadClass(main).getMethod("inside", InputStream.class, PrintStream.class, PrintStream.class)
                        .invoke(null, asks.in, new PrintStream(says.out, true, StandardCharsets.UTF_8), new PrintStream(log.out, true, StandardCharsets.UTF_8));
                code = 0;
            } catch (Throwable error) {
                Log.error("the Java connector inside the app ended", error instanceof InvocationTargetException wrapped ? wrapped.getCause() : error);
            }
            says.end();
            log.end();
            end.complete(code);
        });
        thread.setContextClassLoader(loader);
        thread.start();
    }

    /** As the java launcher reads an argument file: words, some of them in quotes. */
    private static List<String> words(String text) {
        return Pattern.compile("\"([^\"]*)\"|(\\S+)").matcher(text).results().map(m -> m.group(1) != null ? m.group(1) : m.group(2)).toList();
    }

    @Override public OutputStream getOutputStream() { return asks.out; }
    @Override public InputStream getInputStream() { return says.in; }
    @Override public InputStream getErrorStream() { return log.in; }
    @Override public boolean isAlive() { return !end.isDone(); }
    @Override public long pid() { return ProcessHandle.current().pid(); }
    @Override public int waitFor() throws InterruptedException {
        try {
            return end.get();
        } catch (ExecutionException never) {
            return 1;
        }
    }

    @Override
    public int exitValue() {
        if (!end.isDone()) throw new IllegalThreadStateException("the Java connector is running");
        return end.join();
    }

    @Override public void destroy() { asks.end(); }
}
