package chatsgate.whatsappfx.cobalt;

import java.io.*;
import java.util.*;

/** The relay of the Cobalt fork (tools/relay-standin), with a place for each side of a call, one call after another. */
final class Relay {
    final Process process = new ProcessBuilder(System.getProperty("wfx.relay"), "-legs", "2", "-again", "-seconds", "120").redirectErrorStream(true).start();
    final List<Integer> ports = new ArrayList<>();
    final StringBuffer log = new StringBuffer();
    String certificate;

    Relay() throws IOException {
        var lines = new BufferedReader(new InputStreamReader(process.getInputStream()));
        for (var line = lines.readLine(); !line.equals("ready"); line = lines.readLine()) {
            if (line.startsWith("port ")) ports.add(Integer.parseInt(line.substring(5)));
            if (line.startsWith("fingerprint ")) certificate = line.substring(12);
        }
        Thread.ofVirtual().start(() -> lines.lines().forEach(line -> log.append(line).append('\n')));
    }
}
