package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class AttachTest {

    @Test
    void aPictureWithEmptyTransparencyIsSolidAndOthersStay() {
        assertArrayEquals(new int[]{0xff112233, 0xffffffff}, Attach.solid(new int[]{0x00112233, 0x00ffffff}));
        var partly = new int[]{0x00112233, 0x80ffffff, 0xff000000};
        assertArrayEquals(partly.clone(), Attach.solid(partly));
    }
}
