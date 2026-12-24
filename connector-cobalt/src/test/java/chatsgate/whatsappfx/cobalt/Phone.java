package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.util.*;

/** One end of a call: a connector, and in place of the app a microphone that hums a tone of its own and an ear that keeps what it hears. */
final class Phone {
    final Lines connector;
    final String name, number;
    final double hertz;
    final List<JsonObject> told = new ArrayList<>();
    private final ByteArrayOutputStream ear = new ByteArrayOutputStream();
    private Socket line;
    final StringBuilder map = new StringBuilder(); // of what was heard, a sign for each tenth of a second
    int seen;

    Phone(Lines connector, String name, String number, double hertz) {
        this.connector = connector;
        this.name = name;
        this.number = number;
        this.hertz = hertz;
    }

    JsonObject state(int from, String state) throws Exception {
        return connector.await(from, "callstate " + state, line -> line.has("event") && line.get("event").getAsString().equals("callstate")
                && line.getAsJsonObject("data").get("state").getAsString().equals(state)).getAsJsonObject("data");
    }

    /** Connects to the call's sound as the app does. */
    void talk(JsonObject opened) throws Exception {
        ear.reset();
        var socket = line = new Socket(InetAddress.getLoopbackAddress(), opened.get("audioPort").getAsInt());
        socket.setTcpNoDelay(true);
        socket.getOutputStream().write((opened.get("audioToken").getAsString() + "\n").getBytes());
        Thread.ofVirtual().start(() -> {
            try (var in = socket.getInputStream()) {
                var bytes = new byte[1920];
                while (in.readNBytes(bytes, 0, 1920) == 1920) synchronized (ear) { ear.write(bytes); }
            } catch (IOException over) {
                // hung up
            }
        });
        Thread.ofPlatform().daemon().start(() -> hum(socket));
    }

    private void hum(Socket socket) {
        var begin = System.nanoTime();
        try {
            for (var n = 0L; ; n++) {
                var frame = ByteBuffer.allocate(1920).order(ByteOrder.LITTLE_ENDIAN);
                for (var i = 0; i < 960; i++) {
                    var t = (n * 960 + i) / 16000.0;
                    frame.putShort((short) (6000 * Math.sin(2 * Math.PI * hertz * t) * (1.2 + Math.sin(2 * Math.PI * 3 * t)) / 2));
                }
                var wait = begin + n * 60_000_000 - System.nanoTime();
                if (wait > 0) Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
                socket.getOutputStream().write(frame.array());
            }
        } catch (IOException | InterruptedException over) {
            // hung up
        }
    }

    int heard() { synchronized (ear) { return ear.size() / 2; } }

    /** What the ear got from sample {@code from} on: seconds, silent tenths of a second, and the part of it that is the other one's tone. */
    double[] ear(int from, double hertz) {
        short[] pcm;
        synchronized (ear) {
            pcm = new short[ear.size() / 2 - from];
            ByteBuffer.wrap(ear.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).position(from * 2).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        }
        map.setLength(0);
        double silent = 0, tone = 0, all = 0;
        for (var at = 0; at + 1600 <= pcm.length; at += 1600) {
            double re = 0, im = 0, sum = 0;
            for (var i = 0; i < 1600; i++) {
                double x = pcm[at + i];
                re += x * Math.cos(2 * Math.PI * hertz * i / 16000);
                im += x * Math.sin(2 * Math.PI * hertz * i / 16000);
                sum += x * x;
            }
            var still = Math.sqrt(sum / 1600) < 100;
            map.append(still ? '.' : '#');
            if (still) silent++;
            else { tone += 2 * (re * re + im * im) / 1600; all += sum; }
        }
        return new double[]{pcm.length / 16000.0, silent, all == 0 ? 0 : 100 * tone / all};
    }

    /** Everything about calls the app was told since the last time, without what differs from run to run. */
    JsonObject news(String callId) {
        synchronized (connector.all) {
            var list = new JsonArray();
            connector.all.subList(seen, connector.all.size()).stream().filter(each -> each.has("event") && each.get("event").getAsString().startsWith("call")).forEach(each -> {
                var data = JsonParser.parseString(each.toString().replace(callId, "CALL")).getAsJsonObject();
                if (data.getAsJsonObject("data").has("sound")) return;
                data.getAsJsonObject("data").remove("ts");
                list.add(data);
            });
            seen = connector.all.size();
            var all = new JsonObject();
            all.add("told", list);
            return all;
        }
    }
}
