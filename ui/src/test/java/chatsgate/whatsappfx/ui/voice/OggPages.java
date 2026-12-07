package chatsgate.whatsappfx.ui.voice;

import module java.base;

/** An Ogg file read back for the tests: its pages (with whether each checksum is right) and the packets they carry. */
final class OggPages {

    record Page(int flags, long granule, int serial, int sequence, boolean crcOk, List<byte[]> packets) {}

    final List<Page> pages = new ArrayList<>();

    OggPages(byte[] data) {
        var at = 0;
        var partial = new ByteArrayOutputStream();
        while (at < data.length) {
            if (!new String(data, at, 4, StandardCharsets.US_ASCII).equals("OggS") || data[at + 4] != 0) throw new IllegalStateException("no page at " + at);
            var b = ByteBuffer.wrap(data, at, data.length - at).order(ByteOrder.LITTLE_ENDIAN);
            var flags = data[at + 5] & 0xff;
            var granule = b.getLong(at + 6);
            var serial = b.getInt(at + 14);
            var seq = b.getInt(at + 18);
            var crc = b.getInt(at + 22);
            var segs = data[at + 26] & 0xff;
            var len = 27 + segs;
            var body = at + len;
            var packets = new ArrayList<byte[]>();
            for (var s = 0; s < segs; s++) {
                var l = data[at + 27 + s] & 0xff;
                partial.write(data, body, l);
                body += l;
                len += l;
                if (l < 255) { packets.add(partial.toByteArray()); partial.reset(); }
            }
            var copy = Arrays.copyOfRange(data, at, at + len);
            Arrays.fill(copy, 22, 26, (byte) 0);
            pages.add(new Page(flags, granule, serial, seq, OggOpus.crc(copy) == crc, packets));
            at += len;
        }
    }

    List<byte[]> audio() {
        return pages.stream().skip(2).flatMap(p -> p.packets().stream()).toList();
    }
}
