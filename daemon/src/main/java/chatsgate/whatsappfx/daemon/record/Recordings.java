package chatsgate.whatsappfx.daemon.record;

import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.core.MediaPlacer;
import chatsgate.whatsappfx.wire.Paths2;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import module java.base;

/**
 * The recorded calls: one {@code <stem>.json} each under the calls folder, and the calls of this run by id, so a transcript saved
 * after the call finds the folder its audio went to. The stem and the drive folder follow the attachments' rule
 * ({@link MediaPlacer}: {@code <root>/<number>/<chat>/<year>/<yyyyMMdd_HHmm>_<8 of the call id>_call-<contact>}), one to one
 * with the call.
 */
public final class Recordings {

    static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    static final Map<String, Recording> THIS_RUN = new ConcurrentHashMap<>();

    private Recordings() {}

    /** calls/ in the data folder. */
    public static Path folder() { return Paths2.home().resolve("calls"); }

    /** A new recording's names; nothing written yet. */
    public static Recording begin(String account, String chat, String chatName, String contact, String callId, Path mediaRoot, String driveFolder) {
        var now = Instant.now().getEpochSecond();
        var target = MediaPlacer.target(mediaRoot, driveFolder, chat, chatName, callId, now, "call-" + contact + ".opus", "audio");
        var name = target.getFileName().toString();
        var rec = new Recording().callId(callId).account(account).chat(chat).contact(contact).startedAt(now)
                .stem(name.substring(0, name.length() - ".opus".length())).driveDir(target.getParent().toString());
        THIS_RUN.put(key(callId, chat), rec);
        return rec;
    }

    /** One call can be on two numbers of this app at once (one calls the other): the call id and the chat name one side. */
    static String key(String callId, String chat) { return callId + "|" + chat; }

    public static Recording ofThisRun(String callId, String chat) { return callId == null ? null : THIS_RUN.get(key(callId, chat)); }

    public static synchronized void save(Path folder, Recording rec) {
        try {
            Files.createDirectories(folder);
            JSON.writerWithDefaultPrettyPrinter().writeValue(folder.resolve(rec.stem() + ".json").toFile(), rec);
        } catch (IOException e) {
            Log.warn("call recording record not saved: " + e.getMessage());
        }
    }

    /** Every recording kept under {@code folder}, oldest first. */
    public static List<Recording> list(Path folder) {
        if (!Files.isDirectory(folder)) return List.of();
        try (var s = Files.list(folder)) {
            return s.filter(p -> p.toString().endsWith(".json")).map(Recordings::read).filter(Objects::nonNull)
                    .sorted(Comparator.comparingLong(Recording::startedAt)).toList();
        } catch (IOException e) {
            Log.warn("call recordings not listed: " + e.getMessage());
            return List.of();
        }
    }

    static Recording read(Path p) {
        try {
            return JSON.readValue(p.toFile(), Recording.class);
        } catch (IOException e) {
            Log.warn("unreadable call recording record " + p.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * The transcript of a call of this run was saved: a copy goes next to its audio on the drive, same stem, ".md". Nothing when the
     * call was not answered or placed here.
     */
    public static void transcriptSaved(Path folder, String callId, String chat, Path md) {
        var rec = ofThisRun(callId, chat);
        if (rec != null) fileTranscript(folder, rec, md);
    }

    /** The transcript {@code md} beside the recording's audio on the drive, and named in its record. */
    static void fileTranscript(Path folder, Recording rec, Path md) {
        synchronized (rec) {
            rec.transcript(md.toString());
            try {
                var target = Path.of(rec.driveDir()).resolve(rec.stem() + ".md");
                Files.createDirectories(target.getParent());
                Files.copy(md, target, StandardCopyOption.REPLACE_EXISTING);
                rec.driveTranscript(target.toString());
                Log.info("call transcript filed next to the call's audio: " + target.getFileName());
            } catch (IOException e) {
                Log.warn("call transcript not filed on the drive: " + e.getMessage());
            }
            if (rec.local() != null || rec.drive() != null) save(folder, rec);
        }
    }
}
