package chatsgate.whatsappfx.daemon;

import chatsgate.whatsappfx.core.Json;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.call.CallOps;
import chatsgate.whatsappfx.daemon.call.CallSession;
import chatsgate.whatsappfx.daemon.call.LiveCalls;
import chatsgate.whatsappfx.daemon.call.OwnNumbers;
import chatsgate.whatsappfx.daemon.record.AudioDeletion;
import chatsgate.whatsappfx.daemon.record.CallFiling;
import chatsgate.whatsappfx.daemon.record.CallRecorder;
import chatsgate.whatsappfx.daemon.record.Orphans;
import chatsgate.whatsappfx.daemon.record.Recordings;
import chatsgate.whatsappfx.daemon.transcribe.AfterCall;
import chatsgate.whatsappfx.daemon.transcribe.CallTranscription;
import com.google.gson.JsonObject;

import module java.base;

/**
 * Call recordings for one app: every call answered or placed here is named at its start (so its transcript can be filed beside its
 * audio) and recorded when {@code callAudioRecord} is on, whatever the transcription does; listing and the privacy deletion for
 * whatsappcli.
 */
public final class CallRecords {

    private CallRecords() {}

    public static Path folder() { return Recordings.folder(); }

    public static void started(Hub hub, CallSession s) {
        var contact = CallOps.nameOf(hub, s.chat());
        var rec = Recordings.begin(hub.account, s.chat(), hub.media.chatName(s.chat()), contact, s.callId(), mediaRoot(hub, s), hub.driveFolder());
        // "after the call" (PRP 0023) transcribes the recording, so the call is recorded for it even when Call recording is off
        var keep = hub.config.callAudioRecord();
        var after = hub.config.transcribeAfter();
        if (!keep && !after) return;
        var folder = folder();
        var wav = folder.resolve(rec.stem() + ".wav");
        // the record goes down now, not only when the call is filed: a recording left behind by a stop can then be filed at the next start
        if (keep) Recordings.save(folder, rec.local(wav.toString()));
        var done = LiveCalls.finishing("recording of " + s.callId());
        CallRecorder.attach(s, wav, seconds -> {
            try {
                // not when the transcript was made live (F6 in the call window) or when nobody spoke
                if (after && seconds >= 0.5 && !CallTranscription.takeLive(s.callId(), s.chat())) {
                    var md = AfterCall.run(hub.config, wav, contact, s.callId(), CallVocabulary.frequent(hub));
                    if (md != null) Recordings.transcriptSaved(folder, s.callId(), s.chat(), md);
                }
                if (keep) CallFiling.file(rec, folder, wav, seconds, hub.config.callAudioKeepLocal(), hub.ingest::message);
                else Files.deleteIfExists(wav);
            } catch (IOException e) {
                Log.warn("call " + s.callId() + ": temporary recording not removed: " + e.getMessage());
            } finally {
                done.run();
            }
        });
        Log.info("call " + s.callId() + " (" + hub.account + "): recording to " + wav.getFileName());
    }

    /** At start: recordings a stop left unfinished are made compact and filed, each with what its transcript holds (PRP 0013). */
    public static void recoverOrphans(Accounts accounts) {
        Thread.ofVirtual().name("call-orphans").start(() -> {
            try {
                var done = Orphans.recover(folder(), chatsgate.whatsappfx.wire.Paths2.home().resolve("transcripts"), accounts.config.callAudioKeepLocal(),
                        account -> accounts.all().stream().filter(h -> h.account.equals(account)).findFirst().<java.util.function.Consumer<JsonObject>>map(h -> h.ingest::message).orElse(row -> { }));
                if (!done.isEmpty()) Log.info("unfinished call recordings filed at start: " + String.join(", ", done));
            } catch (RuntimeException e) {
                Log.warn("unfinished call recordings not looked at: " + e);
            }
        });
    }

    /** The attachments folder; the test folder (WHATSAPPFX_CALL_MEDIA_FOLDER) only for a call between this app's own numbers. */
    static Path mediaRoot(Hub hub, CallSession s) {
        return OwnNumbers.of(hub.accounts).test(s.peer()) ? hub.config.callMediaRoot() : hub.config.mediaRoot();
    }

    /** Every recording, or those of the number named on the command line. */
    public static Map<String, Object> list(Hub hub, JsonObject b) {
        var rows = Recordings.list(folder()).stream().filter(r -> account(hub, b) == null || account(hub, b).equals(r.account())).map(AudioDeletion::describe).toList();
        return Map.of("recordings", rows, "folder", folder().toString());
    }

    /** Without {@code yes} only says what would go. Exactly one of {@code call}, {@code olderThanDays}, {@code all}. */
    public static Map<String, Object> delete(Accounts accounts, Hub hub, JsonObject b) {
        var callId = Json.str(b, "call");
        var days = Json.num(b, "olderThanDays");
        var all = Boolean.TRUE.equals(Json.bool(b, "all"));
        if ((callId != null ? 1 : 0) + (days != null ? 1 : 0) + (all ? 1 : 0) != 1)
            throw new IllegalArgumentException("say which: --call <id>, --older-than <days> or --all");
        var chosen = AudioDeletion.select(Recordings.list(folder()), account(hub, b), callId, days == null ? null : days.intValue(), all);
        var yes = Boolean.TRUE.equals(Json.bool(b, "yes"));
        var out = new LinkedHashMap<String, Object>();
        out.put("dryRun", !yes);
        out.put("recordings", chosen.stream().map(AudioDeletion::describe).toList());
        out.put("transcripts", "kept");
        if (!yes) {
            out.put("next", chosen.isEmpty() ? "nothing to delete" : "add --yes to delete the audio of these " + chosen.size() + " call(s); their transcripts stay");
            return out;
        }
        for (var r : chosen) {
            var row = AudioDeletion.delete(folder(), r);
            var owner = accounts.all().stream().filter(h -> h.account.equals(r.account())).findFirst().orElse(null);
            if (owner == null) continue;
            owner.ingest.message(row);
            owner.ingest.message(AudioDeletion.deletedRow(r));
        }
        out.put("deleted", chosen.size());
        return out;
    }

    static String account(Hub hub, JsonObject b) { return Boolean.TRUE.equals(Json.bool(b, "_unnamed")) ? null : hub.account; }
}
