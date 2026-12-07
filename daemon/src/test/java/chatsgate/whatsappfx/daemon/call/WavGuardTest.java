package chatsgate.whatsappfx.daemon.call;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The WAV test ports, set for the whole app, reach only calls between its own numbers, decided by who the CONNECTOR says the other
 * side is: a call answered with one's own number named next to a stranger's call id, a stranger's call ringing here, a call whose
 * other side the connector did not name, all get the real devices.
 */
class WavGuardTest {

    static final String ME = "15550001111@s.whatsapp.net", MY_OTHER_LID = "99990002222@lid", STRANGER = "15550009999@s.whatsapp.net";
    static final short WAV_LEVEL = 3333;

    @TempDir Path dir;
    final FakeDevices real = new FakeDevices();

    ConnectorCallEngine engine(FakeConnectorAudio audio, String peer) throws Exception {
        try (var spk = WavSpeakerPort.open(dir.resolve("mic-acc.wav"))) {
            for (var i = 0; i < 20; i++) spk.frame(FakeDevices.frame(WAV_LEVEL));
        }
        var devices = WavDevices.of(dir.resolve("mic-{account}.wav").toString(), dir.resolve("spk-{account}-{callid}.wav").toString(), "acc", WavDevicesTest.OWN, real);
        ConnectorVerbs verbs = (cmd, args) -> {
            var r = new JsonObject();
            r.addProperty("callId", String.valueOf(args.getOrDefault("callId", "P1")));
            r.addProperty("state", "connecting");
            r.addProperty("taken", true);
            if (peer != null) r.addProperty("chat", peer);
            r.addProperty("audioPort", audio.port());
            r.addProperty("audioToken", audio.token);
            return r;
        };
        return new ConnectorCallEngine("acc", verbs, () -> "live", devices, s -> {});
    }

    @Test
    void namingMyOwnNumberWithAStrangersCallIdStillGetsTheRealMicrophone() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = engine(audio, STRANGER).answer(ME, "C1", false);
            assertNotNull(audio.nextWith(real.level), "the real microphone reaches the connector");
            assertEquals(1, real.micOpened.get());
            assertNull(audio.nextWith(WAV_LEVEL), "never the test voice");
            assertFalse(Files.exists(dir.resolve("spk-acc-C1.wav")), "the stranger's voice is not written to the test file");
            s.hangup();
        }
    }

    @Test
    void aCallBetweenMyOwnNumbersUsesTheWavs() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = engine(audio, MY_OTHER_LID).answer(ME, "C2", false);
            assertNotNull(audio.nextWith(WAV_LEVEL), "the test voice reaches the connector");
            assertEquals(0, real.micOpened.get(), "no real microphone");
            assertEquals(0, real.speakerOpened.get(), "no real speaker");
            s.hangup();
        }
    }

    @Test
    void aCallWhoseOtherSideTheConnectorDidNotNameGetsTheRealDevices() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = engine(audio, null).place(MY_OTHER_LID, false);
            assertNotNull(audio.nextWith(real.level));
            assertEquals(1, real.micOpened.get());
            s.hangup();
        }
    }

    /** What call-answer --own-only checks before anything is sent: the connector's record of who rings, gone once answered or ended. */
    @Test
    void theRingingCallsPeerIsTheConnectorsRecord() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, MY_OTHER_LID);
            assertNull(e.ringingPeer("C4"), "nothing rings yet");
            var ring = new JsonObject();
            ring.addProperty("callId", "C4");
            ring.addProperty("state", "ringing");
            ring.addProperty("taken", false);
            ring.addProperty("chat", STRANGER);
            e.onState(ring);
            assertEquals(STRANGER, e.ringingPeer("C4"));
            assertFalse(WavDevicesTest.OWN.test(e.ringingPeer("C4")), "--own-only would refuse it");
            ring.addProperty("state", "ended");
            e.onState(ring);
            assertNull(e.ringingPeer("C4"), "an ended call is not ringing");
            ring.addProperty("callId", "C5");
            ring.addProperty("state", "ringing");
            ring.addProperty("chat", MY_OTHER_LID);
            e.onState(ring);
            assertTrue(WavDevicesTest.OWN.test(e.ringingPeer("C5")));
            e.answer(ME, "C5", false).hangup();
            assertNull(e.ringingPeer("C5"), "an answered call is not ringing");
        }
    }

    @Test
    void aStrangersCallRingingHereWarmsTheRealSpeaker() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var e = engine(audio, STRANGER);
            var ring = new JsonObject();
            ring.addProperty("callId", "C3");
            ring.addProperty("state", "ringing");
            ring.addProperty("taken", false);
            ring.addProperty("chat", STRANGER);
            e.onState(ring);
            ConnectorCallEngineTest.waitFor(() -> real.speakerOpened.get() == 1);
            assertFalse(Files.exists(dir.resolve("spk-acc-C3.wav")));
            ring.addProperty("state", "ended");
            e.onState(ring);
            ConnectorCallEngineTest.waitFor(() -> real.speakerClosed.get() == 1);
            assertEquals(0, real.micOpened.get(), "and no microphone while it rings");
        }
    }
}
