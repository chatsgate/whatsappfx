package chatsgate.whatsappfx.ui.chat;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/**
 * The keys of "Forward to": letters search; Down goes from the search box into the list, Up from its first row back; in the list
 * the arrows, Home and End move, Space ticks, a letter or Backspace goes on in the search box; Enter forwards; Esc clears the
 * search, then cancels. While sending only Enter and Esc count, and close the window once it is done.
 */
final class PickKeys {

    final ForwardPicker p;

    PickKeys(ForwardPicker p) {
        this.p = p;
    }

    void pressed(KeyEvent e) {
        var c = e.getCode();
        if (p.run != null) { if ((c == KeyCode.ENTER || c == KeyCode.ESCAPE) && p.run.finished()) p.stage.close(); e.consume(); return; }
        var inList = p.view.isFocused();
        var at = p.view.getSelectionModel().getSelectedIndex();
        switch (c) {
            case ESCAPE -> { if (!p.search.getText().isEmpty()) { p.search.clear(); p.search.requestFocus(); } else p.stage.close(); }
            case ENTER -> p.send();
            case DOWN -> { if (inList) cursor(at + 1); else { p.view.requestFocus(); cursor(Math.max(0, at)); } }
            case UP -> { if (inList && at <= 0) p.search.requestFocus(); else cursor(at - 1); }
            case HOME, END -> { if (!inList) return; cursor(c == KeyCode.HOME ? 0 : p.shown.size() - 1); }
            case SPACE -> { if (!inList) return; p.toggle(p.view.getSelectionModel().getSelectedItem()); }
            case BACK_SPACE -> { if (!inList) return; p.search.requestFocus(); p.search.end(); p.search.deletePreviousChar(); }
            default -> { return; }
        }
        e.consume();
    }

    /** A letter typed in the list goes on in the search box. */
    void typedInList(KeyEvent e) {
        var ch = e.getCharacter();
        if (ch.isEmpty() || ch.equals(" ") || Character.isISOControl(ch.charAt(0))) return;
        p.search.requestFocus();
        p.search.appendText(ch);
        e.consume();
    }

    void cursor(int i) {
        if (p.shown.isEmpty()) return;
        var at = Math.clamp(i, 0, p.shown.size() - 1);
        p.view.getSelectionModel().select(at);
        Flows.reveal(p.view, at);
    }
}
