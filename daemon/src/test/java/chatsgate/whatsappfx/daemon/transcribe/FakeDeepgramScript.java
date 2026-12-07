package chatsgate.whatsappfx.daemon.transcribe;

import io.javalin.websocket.WsContext;

/** What the fake Deepgram answers: connection number (from 1), samples received on it so far, a control message or null, where to send. */
@FunctionalInterface
interface FakeDeepgramScript {
    void on(int conn, long samples, String control, WsContext ctx);
}
