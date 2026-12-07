package chatsgate.whatsappfx.daemon.call;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** Which speakers get the echo hint: the room yes, anything worn no; the default as Windows says, unknown as the room. */
class SpeakerKindTest {

    @Test
    void namedDevicesByTheirName() {
        Supplier<Boolean> never = () -> { throw new AssertionError("a named device does not ask Windows"); };
        assertTrue(SpeakerKind.loudspeaker("Speakers (Realtek(R) Audio)", never));
        assertTrue(SpeakerKind.loudspeaker("DELL U2723QE (NVIDIA High Definition Audio)", never));
        assertFalse(SpeakerKind.loudspeaker("Headphones (WH-1000XM4 Stereo)", never));
        assertFalse(SpeakerKind.loudspeaker("Headset Earphone (Jabra EVOLVE 20)", never));
        assertFalse(SpeakerKind.loudspeaker("Earbuds (Galaxy Buds2)", never));
        assertFalse(SpeakerKind.loudspeaker("Hands-Free AG Audio", never));
    }

    @Test
    void theDefaultAsWindowsSaysUnknownIsTheRoom() {
        assertFalse(SpeakerKind.loudspeaker("system default", () -> true));
        assertFalse(SpeakerKind.loudspeaker("Primary Sound Driver", () -> true));
        assertTrue(SpeakerKind.loudspeaker("system default", () -> false));
        assertTrue(SpeakerKind.loudspeaker("system default", () -> null));
    }

    @Test
    void theSessionSaysItOnlyForTheRoom() {
        var room = new FakePort(f -> {}, () -> {});
        room.loudspeaker = true;
        var worn = new FakePort(f -> {}, () -> {});
        var mic = new FakePort(f -> {}, () -> {});
        var s = new StubCallSession("C1", "15551230001@s.whatsapp.net", false, false, null, null, 60);
        s.sound(mic, room);
        assertNotNull(s.echoHint());
        s.sound(mic, worn);
        assertNull(s.echoHint());
        s.sound(new NoDevice(true, "none"), room);
        assertNull(s.echoHint(), "no microphone, no echo");
    }
}
