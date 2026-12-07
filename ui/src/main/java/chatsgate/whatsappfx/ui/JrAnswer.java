package chatsgate.whatsappfx.ui;

import datapotter.datahelper.Data;

/**
 * jr's answer for one exe to {@code -Xjr:update -Xjr:batch}: status {@code updated}, {@code current} or {@code error}, the version
 * the exe was, the version it moved to (updated only), and jr's own message.
 */
@Data
public final class JrAnswer extends JrAnswer_A {

    String status;
    String version;
    String latest;
    String message;

    static JrAnswer error(String message) {
        return new JrAnswer().status("error").message(message);
    }
}
