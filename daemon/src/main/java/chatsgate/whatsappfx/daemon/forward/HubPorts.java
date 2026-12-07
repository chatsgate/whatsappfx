package chatsgate.whatsappfx.daemon.forward;

import chatsgate.whatsappfx.core.model.WaMessage;
import chatsgate.whatsappfx.daemon.Hub;
import com.google.gson.JsonObject;

import module java.base;

import static datapotter.arcadedbhelper.Query.query;

/**
 * The real ports of one number: its connector, and a download through the app's own queue into the attachments folder (as
 * Open does, whatever the chat's policy and size cap, because a person asked for this message), waited for up to three minutes.
 */
public final class HubPorts implements Ports {

    final Hub hub;

    public HubPorts(Hub hub) {
        this.hub = hub;
    }

    @Override
    public JsonObject call(String cmd, Map<String, Object> args, long timeoutSeconds) throws Exception {
        return hub.connector.call(cmd, args, timeoutSeconds);
    }

    @Override
    public Path fetch(String chat, String id) throws Exception {
        var started = hub.media.fetch(chat, id);
        if (!"queued".equals(started)) throw new IllegalStateException("the file could not be downloaded: " + started);
        for (var i = 0; i < 360; i++) {
            Thread.sleep(500);
            var row = query(hub.index.db(), WaMessage.TYPEDEF).eq(WaMessage.$key, WaMessage.keyOf(hub.account, chat, id)).firstOrNull();
            var state = row == null ? null : row.mediaState();
            if ("done".equals(state) && row.localPath() != null && Files.isRegularFile(Path.of(row.localPath()))) return Path.of(row.localPath());
            if ("expired".equals(state)) throw new IllegalStateException(Forwards.EXPIRED);
            if ("failed".equals(state) || "toolarge".equals(state)) throw new IllegalStateException("the file could not be downloaded (" + state + ")");
        }
        throw new IllegalStateException("the file is still downloading; forward it again in a moment");
    }
}
