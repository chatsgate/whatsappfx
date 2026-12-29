package chatsgate.whatsappfx.ui;

import chatsgate.whatsappfx.core.KeyStore;
import javafx.scene.control.TextArea;

/** Shown once, the first time the session key is made on this PC: the key as text to write down, so a lost key does not mean linking again. FX thread. */
final class RecoveryCodeDialog {

    private RecoveryCodeDialog() {}

    static void show() {
        var code = new TextArea(KeyStore.recoveryCode());
        code.setEditable(false);
        code.setWrapText(true);
        code.setPrefRowCount(2);
        code.getStyleClass().add("ask-code");
        Ask.over(null, "WhatsappFx recovery code").head("Write this code down and keep it somewhere safe")
                .text("It opens this computer's WhatsappFx data if the key kept by the system is lost. Without it a lost key means linking again.")
                .add(code).width(540).yes("Done").show();
    }
}
