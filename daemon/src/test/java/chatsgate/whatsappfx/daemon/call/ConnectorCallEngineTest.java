package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.CallPhase.*;
import static org.junit.jupiter.api.Assertions.*;

/** The engine, its sessions and the audio bridge, against a stand-in connector and stand-in devices: no account, no microphone. */
class ConnectorCallEngineTest {

    final List<String> verbsSent = new CopyOnWriteArrayList<>();
    final List<CallSession> shown = new CopyOnWriteArrayList<>();
    final FakeDevices devices = new FakeDevices();

    ConnectorCallEngine engine(FakeConnectorAudio audio, String firstState) {
        ConnectorVerbs verbs = (cmd, args) -> {
            verbsSent.add(cmd + " " + new TreeMap<>(args));
            var r = state("C1", firstState);
            r.addProperty("audioPort", audio.port());
            r.addProperty("audioToken", audio.token);
            return r;
        };
        return new ConnectorCallEngine("test", verbs, () -> "live", devices, shown::add);
    }

    static JsonObject state(String id, String state) {
        var d = new JsonObject();
        d.addProperty("callId", id);
        d.addProperty("state", state);
        d.addProperty("taken", true);
        return d;
    }

    @Test
    void placedCallOpensSoundOnlyOnceTheOtherSidePicksUp() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "calling");
            var s = e.place("15551230001@s.whatsapp.net", false);
            assertEquals(CALLING, s.phase());
            assertEquals(List.of(s), shown, "the window is told about every call");
            assertEquals("call.place {to=15551230001@s.whatsapp.net, video=false}", verbsSent.getFirst());

            e.onState(state("C1", "ringing"));
            assertEquals(RINGING, s.phase());
            Thread.sleep(300);
            assertEquals(0, devices.micOpened.get(), "no microphone while it rings");

            var local = new CopyOnWriteArrayList<short[]>();
            var remote = new CopyOnWriteArrayList<short[]>();
            s.addTap((id, dir, samples, t) -> (dir == PcmDirection.LOCAL ? local : remote).add(samples.clone()));
            e.onState(state("C1", "connecting"));
            assertNotNull(audio.nextWith((short) 1000), "the microphone reaches the connector");
            assertEquals(1, devices.micOpened.get());

            e.onState(state("C1", "active"));
            e.onState(state("C1", "connecting"));
            assertEquals(ACTIVE, s.phase(), "a late event never moves a call back");

            var sound = state("C1", "active");
            sound.addProperty("sound", "network 14 voice packets, 1 lost");
            e.onState(sound);
            assertEquals("network 14 voice packets, 1 lost", ((ConnectorCallSession) s).connectorSound, "for the sound check in the log");

            audio.send(FakeDevices.frame((short) 2000));
            var heard = devices.played.poll(3, TimeUnit.SECONDS);
            assertNotNull(heard);
            assertEquals(2000, FakeDevices.first(heard), "the other side reaches the speaker");

            s.mute(true);
            assertNotNull(audio.nextWith((short) 0), "muted, silence is sent");
            Thread.sleep(200);
            assertTrue(verbsSent.contains("call.mute {callId=C1, on=true}"));
            assertTrue(local.stream().anyMatch(f -> f[0] == 1000) && local.stream().anyMatch(f -> f[0] == 0), "the tap hears what was sent");
            assertTrue(remote.stream().anyMatch(f -> f[0] == 2000 && f.length == PcmTap.FRAME_SAMPLES));

            s.hangup();
            assertEquals(ENDED, s.phase());
            assertEquals("hung up here", s.endReason());
            Thread.sleep(300);
            assertTrue(verbsSent.contains("call.hangup {callId=C1}"));
            assertEquals(1, devices.micClosed.get(), "the microphone closes with the call");
            assertNull(e.find("C1"));
        }
    }

    @Test
    void theSpeakerWarmsUpWhileItRingsAndTheCallTakesIt() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "calling");
            var s = e.place("15551230001@s.whatsapp.net", false);
            e.onState(state("C1", "ringing"));
            waitFor(() -> devices.speakerOpened.get() == 1);
            assertEquals(0, devices.micOpened.get(), "the speaker only: never the microphone while it rings");
            e.onState(state("C1", "connecting"));
            assertNotNull(audio.nextWith((short) 1000));
            audio.send(FakeDevices.frame((short) 2000));
            assertNotNull(devices.played.poll(3, TimeUnit.SECONDS), "the warm speaker plays the other side");
            assertEquals(1, devices.speakerOpened.get(), "the call took the warm speaker, it opened no second one");
            s.hangup();
            waitFor(() -> devices.speakerClosed.get() == 1);
        }
    }

    @Test
    void aCallRingingHereWarmsASpeakerAndClosesItWhenItEndsUnanswered() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "connecting");
            var ring = state("C9", "ringing");
            ring.addProperty("taken", false);
            ring.addProperty("chat", "15551230001@s.whatsapp.net");
            e.onState(ring);
            waitFor(() -> devices.speakerOpened.get() == 1);
            var end = state("C9", "ended");
            end.addProperty("taken", false);
            e.onState(end);
            waitFor(() -> devices.speakerClosed.get() == 1);
            ring.addProperty("callId", "G1");
            ring.addProperty("chat", "120363000000000001@g.us");
            e.onState(ring);
            Thread.sleep(200);
            assertEquals(1, devices.speakerOpened.get(), "not for a group call, which is not answered here");
            assertEquals(0, devices.micOpened.get());
        }
    }

    static void waitFor(BooleanSupplier ok) throws InterruptedException {
        var until = System.currentTimeMillis() + 3000;
        while (!ok.getAsBoolean() && System.currentTimeMillis() < until) Thread.sleep(20);
        assertTrue(ok.getAsBoolean());
    }

    @Test
    void anEventThatOvertakesTheReplyIsNotLost() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "connecting");
            e.onState(state("C1", "active"));
            var s = e.answer("15551230001@s.whatsapp.net", "C1", false);
            assertEquals(ACTIVE, s.phase());
            assertEquals("call.accept {callId=C1}", verbsSent.getFirst());
            e.onState(state("C1", "ended"));
            assertEquals(ENDED, s.phase());
            assertEquals("ended", s.endReason());
        }
    }

    @Test
    void theOtherSideEndingClosesTheSoundAndSaysWhy() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "connecting");
            var s = e.answer("15551230001@s.whatsapp.net", "C1", false);
            assertNotNull(audio.nextWith((short) 1000));
            var end = state("C1", "ended");
            end.addProperty("reason", "timeout");
            e.onState(end);
            assertEquals("timeout", s.endReason());
            Thread.sleep(300);
            assertEquals(1, devices.micClosed.get());
        }
    }

    @Test
    void aMicrophoneThatWillNotOpenLeavesTheCallGoingAndSaysSo() throws Exception {
        devices.failMicrophone = true;
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "connecting");
            var s = e.answer("15551230001@s.whatsapp.net", "C1", false);
            assertNotNull(audio.nextWith((short) 0), "silence goes out in place of the microphone");
            audio.send(FakeDevices.frame((short) 2000));
            assertNotNull(devices.played.poll(3, TimeUnit.SECONDS), "the other side is still heard");
            assertTrue(s.phase().live());
            assertTrue(s.noMicrophone());
            assertFalse(s.noSpeaker());
            assertEquals("No microphone: no microphone in this test", s.soundNotice());
            assertFalse(verbsSent.contains("call.hangup {callId=C1}"));
            s.hangup();
        }
    }

    @Test
    void aSpeakerThatWillNotOpenLeavesTheMicrophoneGoing() throws Exception {
        devices.failSpeaker = true;
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "connecting");
            var s = e.answer("15551230001@s.whatsapp.net", "C1", false);
            var heard = new CopyOnWriteArrayList<short[]>();
            s.addTap((id, dir, samples, t) -> { if (dir == PcmDirection.REMOTE) heard.add(samples.clone()); });
            assertNotNull(audio.nextWith((short) 1000), "the microphone still reaches the connector");
            audio.send(FakeDevices.frame((short) 2000));
            var until = System.currentTimeMillis() + 3000;
            while (heard.isEmpty() && System.currentTimeMillis() < until) Thread.sleep(20);
            assertFalse(heard.isEmpty(), "the other side still reaches the taps (transcript, recording)");
            assertTrue(s.noSpeaker());
            assertTrue(s.soundNotice().startsWith("No speaker: "), s.soundNotice());
            assertTrue(s.phase().live());
            s.hangup();
        }
    }

    @Test
    void videoAndAnUnreadyConnectorAreRefused() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, "calling");
            assertThrows(UnsupportedOperationException.class, () -> e.place("1@s.whatsapp.net", true));
            assertTrue(verbsSent.isEmpty());
            var off = new ConnectorCallEngine("test", (c, a) -> new JsonObject(), () -> null, devices, s -> {});
            assertFalse(off.canAnswer() || off.canPlace(), "no engine until the connector says it carries calls");
            var broken = new ConnectorCallEngine("test", (c, a) -> new JsonObject(), () -> "unavailable: hook", devices, s -> {});
            assertFalse(broken.canAnswer());
        }
    }

    @Test
    void callIdsFromTheCallsListAreUnderstood() {
        assertEquals("ABC123", CallOps.callId("call-ABC123-offer"));
        assertEquals("ABC123", CallOps.callId("ABC123"));
        assertEquals(CONNECTING, ConnectorCallSession.phaseOf("waiting"));
        assertNull(ConnectorCallSession.phaseOf("idle"));
    }
}
