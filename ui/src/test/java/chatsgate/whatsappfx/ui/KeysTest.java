package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** PRP 002W: with the keys hidden no text names a key, except a tooltip; with them shown every text does. */
class KeysTest {

    @AfterEach
    void hidden() { Keys.preview(false); }

    @Test
    void aLabelCarriesItsKeyOnlyWhileKeysAreShown() {
        Keys.preview(true);
        assertEquals("Copy number   F2", Keys.label("Copy number", "F2"));
        assertEquals("Call back: F7", Keys.say("Call back: F7", "Call back"));
        Keys.preview(false);
        assertEquals("Copy number", Keys.label("Copy number", "F2"));
        assertEquals("Call back", Keys.say("Call back: F7", "Call back"));
    }

    @Test
    void aTooltipAlwaysNamesItsKey() {
        Keys.preview(false);
        assertEquals("Copy number (F2)", Keys.tip("Copy number", "F2"));
    }

    @Test
    void markedPartsOfASentenceFollowTheSetting() {
        var s = "Off. {F6 in a call window|The call window} turns it on{ (F3)|}.";
        Keys.preview(true);
        assertEquals("Off. F6 in a call window turns it on (F3).", Keys.text(s));
        Keys.preview(false);
        assertEquals("Off. The call window turns it on.", Keys.text(s));
        assertEquals("No marks here", Keys.text("No marks here"));
        assertNull(Keys.text(null));
    }

    @Test
    void noSentenceOfTheSettingsKeepsAKeyWhenHidden() throws Exception {
        Keys.preview(false);
        var named = java.util.regex.Pattern.compile("\\bF([1-9]|1[0-2])\\b");
        for (var marked : new String[]{"never shipped). {F8 imports|A click imports}; x", "{F9 steps|A click steps} through the three."})
            assertFalse(named.matcher(Keys.text(marked)).find(), marked);
    }
}
