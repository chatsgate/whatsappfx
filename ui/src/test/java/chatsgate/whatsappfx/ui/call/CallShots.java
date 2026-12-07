package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.daemon.call.CallPhase;
import javafx.scene.image.Image;

/**
 * The call window in the theme of the moment for PRP 0010's pictures: a made-up call between Asha and Me (the call window
 * preview's own script), wide, talking. Nothing real: a hand-moved session, a scripted transcript, no devices, no connector.
 */
public final class CallShots {

    private CallShots() {}

    public static Image talking(String id) throws Exception {
        var c = Preview.call(id, CallPhase.ACTIVE, 39, true, false, 900, 560);
        c.feed.push(Script.c1a());
        Preview.settle(c);
        var img = Preview.fx(() -> c.w.stage.getScene().snapshot(null));
        Preview.close(c);
        return img;
    }
}
