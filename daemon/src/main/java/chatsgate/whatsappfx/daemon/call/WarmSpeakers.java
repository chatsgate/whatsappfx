package chatsgate.whatsappfx.daemon.call;

import module java.base;

/**
 * Speakers opened while a call still rings, so its sound is heard from the first word: on some PCs a new playback stream takes
 * seconds before it plays (1.5 to 4.5 s measured here, javax.sound and winmm alike). Only the speaker, never the microphone; it
 * plays silence until the call connects and takes it, and is closed when the call ends without that, or after 90 seconds.
 */
final class WarmSpeakers {

    static final long KEEP_MS = 90_000;

    final SoundDevices devices;
    final Map<String, CompletableFuture<PcmPort>> open = new ConcurrentHashMap<>();

    WarmSpeakers(SoundDevices devices) {
        this.devices = devices;
    }

    void warm(String callId, String peer) {
        var f = new CompletableFuture<PcmPort>();
        if (open.putIfAbsent(callId, f) != null) return;
        Thread.ofVirtual().name("call-speaker-warm-" + callId).start(() -> {
            try {
                f.complete(devices.speaker(callId, peer));
            } catch (Exception e) {
                f.completeExceptionally(e);
            }
            try {
                Thread.sleep(KEEP_MS);
            } catch (InterruptedException ignored) {
            }
            cool(callId);
        });
    }

    /** The speaker warmed for this call (it is the caller's now), or null when none was. */
    CompletableFuture<PcmPort> take(String callId) {
        return open.remove(callId);
    }

    void cool(String callId) {
        var f = open.remove(callId);
        if (f != null) f.thenAccept(PcmPort::close);
    }
}
