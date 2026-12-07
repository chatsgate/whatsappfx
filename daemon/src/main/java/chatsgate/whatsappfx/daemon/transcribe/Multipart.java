package chatsgate.whatsappfx.daemon.transcribe;

import java.io.ByteArrayOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;

/** A multipart/form-data body: text fields and one file. */
final class Multipart {

    final String boundary;
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    Multipart(String boundary) { this.boundary = boundary; }

    Multipart field(String name, String value) {
        text("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
        return this;
    }

    Multipart file(String name, String filename, String type, byte[] content) {
        text("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\nContent-Type: " + type + "\r\n\r\n");
        out.writeBytes(content);
        text("\r\n");
        return this;
    }

    byte[] bytes() {
        text("--" + boundary + "--\r\n");
        return out.toByteArray();
    }

    void text(String s) { out.writeBytes(s.getBytes(UTF_8)); }
}
