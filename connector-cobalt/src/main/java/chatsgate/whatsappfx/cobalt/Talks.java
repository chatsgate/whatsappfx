package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.client.linked.LinkedWhatsAppClient;
import com.github.auties00.cobalt.stanza.model.Stanza;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.call.*;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static chatsgate.whatsappfx.cobalt.Commands.need;

/** Answers, places, mutes and ends calls between two people, by voice (callengine*.go). While a call rings here, nothing about it is sent. */
final class Talks {
    private static final long RING_IN_S = 90, RING_OUT_S = Long.getLong("wfx.ring", 60), CONNECT_S = 45, SILENCE_S = Long.getLong("wfx.silence", 20), REPORT_S = 5, KNOWN_MS = 3000;
    private static final ScheduledExecutorService CLOCK = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("calls").factory());

    private final Session session;
    private final ConcurrentMap<String, Talk> talks = new ConcurrentHashMap<>();
    private final Set<String> quick = ConcurrentHashMap.newKeySet(); // picked up before the placing had returned
    private final Map<String, String> placed = Collections.synchronizedMap(new LinkedHashMap<>()); // call id to chat, also after the call: its last stanzas come later

    Talks(Session session) { this.session = session; }

    void listen(LinkedWhatsAppClient client) { client.addCallEndedListener((_, id, _, reason) -> { if (client == session.client) ended(id, reason); }); }

    /** The chat a call was placed to from here, or null. */
    String placedTo(String id) { return placed.get(id); }

    void rings(String id, String chat, boolean video) {
        var talk = new Talk(session.out, id, chat, false, video);
        if (id.isEmpty() || talks.putIfAbsent(id, talk) != null) return;
        talk.tell(null);
        after(RING_IN_S, () -> { if (!talk.taken) over(talk, "rang out here"); });
        if (!video && !chat.endsWith("@g.us")) Thread.startVirtualThread(() -> ringsThere(talk));
    }

    /**
     * Tells the caller that this device rings, as every WhatsApp device does when a call arrives. Held back until the answer, as it was, a call answered
     * after some 15 seconds was ended by the caller's side with "setup_failed", and on the other devices too; answered within 4 seconds it worked.
     */
    private void ringsThere(Talk talk) {
        try {
            engineKnows(talk.id);
            synchronized (talk) {
                if (talk.taken || talk.over || talk.readied) return;
                session.linked().preacceptCall(talk.id);
                talk.readied = true;
            }
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException error) {
            session.out.note("calls: " + talk.id + " the caller could not be told that it rings here: " + error); // answering still tries
        }
    }

    /** What a stanza of the other side, or of another device of ours, says about a call known here. */
    void heard(Stanza stanza, Stanza what) {
        var talk = talks.get(what.getAttributeAsString("call-id", ""));
        if (talk == null) {
            if (quick.size() > 64) quick.clear();
            if (what.hasDescription("accept")) quick.add(what.getAttributeAsString("call-id", ""));
            return;
        }
        var from = stanza.getAttributeAsJid("from").orElse(null);
        var reason = what.getAttributeAsString("reason", "");
        switch (what.description()) {
            case "preaccept" -> { if (talk.placed) { talk.rings = true; talk.tell(null); } }
            case "accept" -> {
                if (!talk.placed) talk.because("answered elsewhere");
                else if (!talk.accepted) {
                    talk.accepted = true;
                    connecting(talk);
                }
            }
            case "reject" -> talk.because(talk.placed ? "rejected" : from != null && from.device() != 0 ? "declined on another device" : "declined on the phone");
            case "terminate" -> talk.because(!reason.isEmpty() ? reason : talk.taken ? "" : "ended");
            case "mute_v2" -> {
                talk.otherMuted = what.getAttributeAsString("mute-state", "").equals("1");
                if (talk.sound != null) talk.sound.heardAt = System.nanoTime();
                if (talk.taken) talk.tell(Out.of("peerMuted", talk.otherMuted));
            }
            default -> { }
        }
    }

    JsonObject accept(JsonObject args) throws Exception {
        voiceOnly(args);
        var id = need(args, "callId");
        var talk = talks.get(id);
        if (talk == null || talk.placed) throw new IllegalStateException("no ringing call \"" + id + "\" (it ended, was answered elsewhere, or rang before calls were on)");
        if (talk.chat.endsWith("@g.us")) throw new IllegalStateException("group calls are not built yet: answer on the phone");
        if (talk.video) throw new IllegalStateException("video calls are not built yet: answer on the phone");
        synchronized (talk) {
            if (talk.taken) throw new IllegalStateException("call \"" + id + "\" is already answered here");
            var sound = talk.open(() -> flows(talk));
            talk.taken = true;
            try {
                engineKnows(id);
                if (!talk.readied) session.linked().preacceptCall(id); // once, however often the answering is tried
                talk.readied = true;
                talk.call = session.linked().acceptCall(offer(talk), sound, sound);
            } catch (RuntimeException error) {
                talk.taken = false;
                sound.shutdown();
                throw new IllegalStateException("the call could not be taken up here: " + error.getMessage() + "; answer on the phone", error);
            }
        }
        var answer = talk.opened();
        CLOCK.execute(() -> connecting(talk)); // the app gets the answer first
        return answer;
    }

    JsonObject place(JsonObject args) throws Exception {
        voiceOnly(args);
        var to = Jid.of(need(args, "to")).toUserJid();
        if (!to.hasUserServer() && !to.hasLidServer()) throw new IllegalArgumentException("only one-to-one calls: group calls are not built yet");
        var early = new CompletableFuture<Talk>();
        var sound = new CallSound(() -> early.thenAccept(this::flows));
        try {
            var call = session.linked().startCall(to, sound, sound);
            var talk = new Talk(session.out, call.callId(), to.toString(), true, false);
            talk.sound = sound;
            talk.call = call;
            placed.put(talk.id, talk.chat);
            talks.put(talk.id, talk);
            early.complete(talk);
            if (call.state() == CallState.ENDED) throw new IllegalStateException("WhatsApp did not take the call: " + call.endReason().map(CallEndReason::wireValue).orElse("no reason given"));
            session.calls.placed(talk, "offer", "");
            CLOCK.execute(() -> {
                talk.tell(null);
                if (!quick.remove(talk.id)) return;
                talk.accepted = true;
                connecting(talk);
            });
            after(RING_OUT_S, () -> { if (!talk.accepted) hangUp(talk, "no answer"); });
            return talk.opened();
        } catch (RuntimeException error) {
            sound.shutdown();
            throw error;
        }
    }

    JsonObject hangUp(JsonObject args) {
        var talk = known(args);
        if (!declined(talk.id)) hangUp(talk, "hangup");
        return Out.of("callId", talk.id, "ended", true);
    }

    JsonObject mute(JsonObject args) {
        var talk = known(args);
        var on = args.has("on") && args.get("on").getAsBoolean();
        talk.muted = on;
        if (talk.sound != null) talk.sound.muted = on;
        if (talk.call != null) talk.call.setAudioMuted(on); // of a call that rings over there it is told with the pick-up
        var told = talk.pickedUp();
        if (told && on) session.linked().muteCall(talk.call);
        else if (told) session.linked().unmuteCall(talk.call);
        return Out.of("callId", talk.id, "muted", on, "peerTold", told);
    }

    /** The red button of the card, for a call that rings here. False: it is not known here. */
    boolean declined(String id) {
        var talk = talks.get(id);
        if (talk == null || talk.taken) return false;
        if (over(talk, "declined here")) session.calls.decline(id, Jid.of(talk.chat)); // told first: the engine reports the end in words of its own
        return true;
    }

    /** The link was reset or ended: no call can go on. */
    void none(String reason) { talks.values().forEach(talk -> over(talk, reason)); }

    IncomingCall offer(Talk talk) {
        var who = Jid.of(talk.chat);
        return new IncomingCall(talk.id, who, who, Instant.now(), talk.video, false, null, false);
    }

    private Talk known(JsonObject args) {
        var id = need(args, "callId");
        var talk = talks.get(id);
        if (talk == null) throw new IllegalStateException("no call \"" + id + "\" here (it ended, or was never seen by this connector)");
        return talk;
    }

    /** The app hears of a call from its stanza, a moment before the engine has read its key. */
    private void engineKnows(String id) throws InterruptedException {
        for (var end = System.currentTimeMillis() + KNOWN_MS; session.store().chatStore().findCallById(id).isEmpty(); Thread.sleep(20)) {
            if (System.currentTimeMillis() > end) throw new IllegalStateException("the calling engine does not know it");
        }
    }

    private void connecting(Talk talk) {
        if (!"connecting".equals(talk.tell(null))) return;
        after(CONNECT_S, () -> { if (!talk.flowing) hangUp(talk, "no audio connection"); });
    }

    private void flows(Talk talk) {
        talk.flowing = true;
        if (!"active".equals(talk.tell(null))) return;
        var ticks = new int[1];
        var every = new CompletableFuture<ScheduledFuture<?>>();
        every.complete(CLOCK.scheduleAtFixedRate(() -> {
            if (talk.over) every.thenAccept(each -> each.cancel(false));
            else if (talk.otherMuted) talk.sound.heardAt = System.nanoTime();
            else if (System.nanoTime() - talk.sound.heardAt > SILENCE_S * 1_000_000_000L) hangUp(talk, "no audio from the other side for " + SILENCE_S + "s");
            if (!talk.over && ++ticks[0] % REPORT_S == 0) talk.tell(Out.of("sound", talk.sound.line()));
        }, 1, 1, TimeUnit.SECONDS));
    }

    private void hangUp(Talk talk, String reason) {
        if (!over(talk, reason) || !talk.taken) return;
        Thread.startVirtualThread(() -> {
            try {
                session.linked().terminateCall(talk.call, CallEndReason.HANGUP);
            } catch (RuntimeException error) {
                session.out.note("calls: hanging up: " + error.getMessage());
            }
        });
    }

    private void ended(String id, CallEndReason reason) {
        var talk = talks.get(id);
        if (talk == null) return;
        var word = talk.because();
        over(talk, !word.isEmpty() ? word : reason == CallEndReason.TIMEOUT ? talk.flowing ? "the connection was lost" : talk.placed && !talk.accepted ? "no answer" : "no audio connection"
                : reason == CallEndReason.UNKNOWN ? "" : reason.wireValue());
    }

    private boolean over(Talk talk, String reason) {
        talks.remove(talk.id, talk);
        if (!talk.end(reason)) return false;
        if (talk.sound != null) session.out.note("calls: " + talk.id + " sound in all: " + talk.sound.line());
        if (talk.placed) session.calls.placed(talk, "terminate", reason);
        return true;
    }

    private static void voiceOnly(JsonObject args) {
        if (args.has("video") && args.get("video").getAsBoolean()) throw new IllegalArgumentException("video calls are not built yet: voice only");
    }

    private static void after(long seconds, Runnable what) { CLOCK.schedule(() -> Thread.startVirtualThread(what), seconds, TimeUnit.SECONDS); }
}
