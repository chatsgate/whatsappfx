package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static chatsgate.whatsappfx.daemon.call.ConnectorCallEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Another microphone or speaker chosen during a call, and a microphone that is unplugged: the call goes on with the new one. */
class DeviceChosenTest {

    final ConnectorCallEngineTest t = new ConnectorCallEngineTest();
    final FakeDevices devices = t.devices;

    @Test
    void aCallMovesToTheChosenMicrophoneAndSpeaker() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = t.engine(audio, "connecting").answer("15551230001@s.whatsapp.net", "C1", false);
            assertNotNull(audio.nextWith((short) 1000));
            devices.level = 1500;
            s.deviceChosen(true);
            assertNotNull(audio.nextWith((short) 1500));
            assertEquals(2, devices.micOpened.get());
            assertEquals(1, devices.micClosed.get(), "the old one closed");
            s.deviceChosen(false);
            assertEquals(2, devices.speakerOpened.get());
            assertEquals(1, devices.speakerClosed.get());
            audio.send(FakeDevices.frame((short) 2000));
            assertNotNull(devices.played.poll(3, TimeUnit.SECONDS));
            assertTrue(s.phase().live());
            s.hangup();
            waitFor(() -> devices.micClosed.get() == 2 && devices.speakerClosed.get() == 2);
        }
    }

    @Test
    void oneThatWillNotOpenLeavesTheOldOne() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = t.engine(audio, "connecting").answer("15551230001@s.whatsapp.net", "C1", false);
            assertNotNull(audio.nextWith((short) 1000));
            devices.failMicrophone = true;
            s.deviceChosen(true);
            assertEquals(0, devices.micClosed.get());
            assertFalse(s.noMicrophone());
            assertNotNull(audio.nextWith((short) 1000));
            s.hangup();
        }
    }

    @Test
    void anUnpluggedMicrophoneIsReplaced() throws Exception {
        try (var audio = new FakeConnectorAudio()) {
            var s = (ConnectorCallSession) t.engine(audio, "connecting").answer("15551230001@s.whatsapp.net", "C1", false);
            assertNotNull(audio.nextWith((short) 1000));
            devices.level = 1700;
            s.audio.mic.close();
            assertNotNull(audio.nextWith((short) 1700));
            assertTrue(s.phase().live());
            assertEquals(2, devices.micOpened.get());
            s.hangup();
        }
    }
}
