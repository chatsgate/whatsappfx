package chatsgate.whatsappfx.core.ai;

import com.sun.net.httpserver.HttpServer;

import module java.base;

/** A stand-in for every provider on 127.0.0.1: answers with {@link #status} and {@link #body} after {@link #delayMs}, and keeps what it was sent. */
public final class FakeProvider implements AutoCloseable {

    final HttpServer server;
    public final List<String> paths = new CopyOnWriteArrayList<>(), bodies = new CopyOnWriteArrayList<>();
    public final List<Map<String, List<String>>> headers = new CopyOnWriteArrayList<>();
    public volatile int status = 200;
    public volatile String body = chat("See you at nine.");
    public volatile long delayMs;

    public FakeProvider() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", x -> {
            paths.add(x.getRequestURI().getPath());
            headers.add(Map.copyOf(x.getRequestHeaders()));
            bodies.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                return;
            }
            var out = body.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(status, out.length);
            x.getResponseBody().write(out);
            x.close();
        });
        server.start();
    }

    public static String chat(String text) { return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + text + "\"}}]}"; }

    public String address() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1"; }

    public AiTarget as(AiProvider p) { return new AiTarget(p, address(), "test-model"); }

    @Override public void close() { server.stop(0); }
}
