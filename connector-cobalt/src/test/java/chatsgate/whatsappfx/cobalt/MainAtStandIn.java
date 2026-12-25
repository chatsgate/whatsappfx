package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.client.WhatsAppClientProxy;
import com.github.auties00.cobalt.wire.linked.device.pairing.ClientAppVersion;

import java.nio.file.*;
import java.util.*;

/** The connector, logging in to the stand-in only: it cannot resolve any name but 127.0.0.1, and knows the stand-in's root key. */
public final class MainAtStandIn {
    public static void main(String[] args) throws Exception {
        closeOff();
        Main.main(args);
    }

    /** As the app runs it in its own JVM. */
    public static void inside(java.io.InputStream asks, java.io.PrintStream says, java.io.PrintStream log) throws Exception {
        closeOff();
        Main.inside(asks, says, log);
    }

    static void closeOff() throws Exception {
        try {
            java.net.InetAddress.getByName("web.whatsapp.com");
            throw new IllegalStateException("this process could reach the real WhatsApp: start it with jdk.net.hosts.file");
        } catch (java.net.UnknownHostException asWanted) {
            // closed
        }
        var address = given("WA_STANDIN").split(":");
        var root = Class.forName("com.github.auties00.cobalt.socket.WhatsAppSocketClient").getDeclaredField("NOISE_ROOT_CA_PUBLIC_KEY");
        root.setAccessible(true);
        System.arraycopy(HexFormat.of().parseHex(address[1]), 0, (byte[]) root.get(null), 0, 32);
        var relay = given("WA_RELAY"); // the certificate of the relay on this PC
        if (relay != null && !relay.isEmpty()) System.arraycopy(HexFormat.of().parseHex(relay), 0, com.github.auties00.cobalt.calls.transport.datachannel.RelayDataChannel.RELAY_CERT_FINGERPRINT_SHA256, 0, 32);
        System.setProperty("https.proxyHost", "127.0.0.1"); // the page with the version number, too
        System.setProperty("https.proxyPort", address[0]);
        Session.prepare = options -> options.proxy(WhatsAppClientProxy.ofHttp("127.0.0.1", Integer.parseInt(address[0]))).clientVersion(ClientAppVersion.of("2.3000.1"));
        Thread.ofPlatform().daemon().start(MainAtStandIn::loseWhenAsked);
    }

    private static Path lose(Session session) { return session.idFile.getParent().resolveSibling("lose"); }

    /** From the command when several numbers share this process, else from the environment. */
    private static String given(String name) { return System.getProperty(name, System.getenv(name)); }

    /** A file "lose" beside its store, with the address of a device: the encryption session with that device is gone, as after a damaged store. */
    private static void loseWhenAsked() {
        while (true) try {
            Session found = null;
            while (found == null) {
                Thread.sleep(50);
                found = Session.started.stream().filter(each -> Files.exists(lose(each))).findFirst().orElse(null);
            }
            var asked = lose(found);
            var device = com.github.auties00.cobalt.wire.core.jid.Jid.of(Files.readString(asked).strip());
            var lost = found.store().signalStore().removeSession(device.toSignalAddress());
            Files.delete(asked);
            Files.writeString(asked.resolveSibling("lost"), String.valueOf(lost));
        } catch (Exception over) {
            Out.log("lose: " + over);
            return;
        }
    }

    /** The command that starts it, with a trust store holding the stand-in's certificate. */
    static List<String> command(Path dir, Path certificate, String... args) throws Exception {
        var store = java.security.KeyStore.getInstance("PKCS12");
        store.load(null, null);
        try (var in = Files.newInputStream(certificate)) {
            store.setCertificateEntry("standin", java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(in));
        }
        try (var out = Files.newOutputStream(dir.resolve("trust.p12"))) {
            store.store(out, "changeit".toCharArray());
        }
        Files.writeString(dir.resolve("hosts"), "127.0.0.1 localhost\n");
        var command = new ArrayList<>(List.of("java", "-Xmx400m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "--add-modules", "jdk.incubator.vector", "--enable-native-access=ALL-UNNAMED",
                "-Djdk.net.hosts.file=" + dir.resolve("hosts"), "-Djavax.net.ssl.trustStore=" + dir.resolve("trust.p12"), "-Djavax.net.ssl.trustStorePassword=changeit",
                "-Dwfx.stall=250", "-Duser.home=" + dir, "-Dcobalt.log.level=" + System.getProperty("wfx.logging", "OFF"), "-cp", System.getProperty("java.class.path"), MainAtStandIn.class.getName()));
        command.addAll(List.of(args));
        return command;
    }
}
