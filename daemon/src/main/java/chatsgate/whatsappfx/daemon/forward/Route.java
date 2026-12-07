package chatsgate.whatsappfx.daemon.forward;

/**
 * How one message goes. Words, a contact and a location go as they are. An attachment goes by the original's keys, nothing
 * uploaded, as WhatsApp forwards, while WhatsApp surely still has the file; it drops files after about two weeks (PRP 0001), so
 * past {@link Forwards#FRESH_S} a copy on this PC is uploaded instead, and with no copy the file is first downloaded, which
 * proves WhatsApp still has it. A file WhatsApp no longer has and that was never saved here cannot go.
 */
public enum Route {
    BODY("as it is"), KEYS("without uploading"), UPLOAD("uploaded from the copy on this PC"), FETCH("downloaded first"), NONE("not forwarded");

    public final String words;

    Route(String words) {
        this.words = words;
    }

    public static Route of(Item it, long now) {
        if (it.refused() != null) return NONE;
        if (!it.media()) return BODY;
        var expired = "expired".equals(it.mediaState());
        if (it.keys() && !expired && now - it.ts() < Forwards.FRESH_S) return KEYS;
        if (it.local() != null) return UPLOAD;
        if (it.keys() && !expired) return FETCH;
        return NONE;
    }

    /** Why an item that cannot go cannot. */
    public static String why(Item it) {
        if (it.refused() != null) return it.refused();
        return "expired".equals(it.mediaState()) ? Forwards.EXPIRED : "the file's keys are not in the journal and there is no copy of it on this PC";
    }
}
