package chatsgate.whatsappfx.ui.voice;

import module java.base;

/**
 * An Ogg Opus stream (RFC 7845), mono, written as the packets come: a page with the OpusHead, a page with the OpusTags, then the audio
 * a page about every second. The last page is marked end of stream and its granule position trims the padding of the last packet, so a
 * player stops where the voice stopped.
 */
final class OggOpus {

    static final int PACKETS_PER_PAGE = 50, MAX_SEGMENTS = 255;
    static final int[] CRC = crcTable();

    final OutputStream out;
    final int serial = new SecureRandom().nextInt(), preSkip;
    final List<byte[]> packets = new ArrayList<>();
    int sequence, segments;
    /** 48 kHz samples of every packet given so far, the pre-skip included. */
    long granule;

    OggOpus(OutputStream out, int inputRate, int preSkip) throws IOException {
        this.out = out;
        this.preSkip = preSkip;
        packets.add(head(inputRate, preSkip));
        page(0x02, 0);
        packets.add(tags());
        page(0, 0);
        granule = preSkip;
    }

    /** One Opus packet lasting {@code samples48k} at 48 kHz. */
    void packet(byte[] data, int samples48k) throws IOException {
        var need = data.length / 255 + 1;
        if (packets.size() == PACKETS_PER_PAGE || segments + need > MAX_SEGMENTS) page(0, granule);
        packets.add(data);
        segments += need;
        granule += samples48k;
    }

    /** The last page; {@code length48k} is how long the sound really is, at 48 kHz. */
    void finish(long length48k) throws IOException {
        page(0x04, Math.min(granule, preSkip + length48k));
        out.flush();
    }

    void page(int flags, long granulePos) throws IOException {
        var lacing = new ByteArrayOutputStream();
        var body = new ByteArrayOutputStream();
        for (var p : packets) {
            for (var n = p.length; ; n -= 255) {
                lacing.write(Math.min(n, 255));
                if (n < 255) break;
            }
            body.write(p);
        }
        var h = ByteBuffer.allocate(27).order(ByteOrder.LITTLE_ENDIAN);
        h.put("OggS".getBytes(StandardCharsets.US_ASCII)).put((byte) 0).put((byte) flags).putLong(granulePos)
                .putInt(serial).putInt(sequence++).putInt(0).put((byte) lacing.size());
        var page = new ByteArrayOutputStream();
        page.write(h.array());
        lacing.writeTo(page);
        body.writeTo(page);
        var bytes = page.toByteArray();
        var crc = crc(bytes);
        ByteBuffer.wrap(bytes, 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc);
        out.write(bytes);
        packets.clear();
        segments = 0;
    }

    static byte[] head(int inputRate, int preSkip) {
        return ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".getBytes(StandardCharsets.US_ASCII))
                .put((byte) 1).put((byte) 1).putShort((short) preSkip).putInt(inputRate).putShort((short) 0).put((byte) 0).array();
    }

    static byte[] tags() {
        var vendor = "WhatsappFx".getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(8 + 4 + vendor.length + 4).order(ByteOrder.LITTLE_ENDIAN).put("OpusTags".getBytes(StandardCharsets.US_ASCII))
                .putInt(vendor.length).put(vendor).putInt(0).array();
    }

    /** Ogg's CRC-32: polynomial 0x04C11DB7, most significant bit first, starting at 0, over the page with its checksum field 0. */
    static int crc(byte[] page) {
        var c = 0;
        for (var b : page) c = (c << 8) ^ CRC[((c >>> 24) ^ (b & 0xff)) & 0xff];
        return c;
    }

    static int[] crcTable() {
        var t = new int[256];
        for (var i = 0; i < 256; i++) {
            var r = i << 24;
            for (var k = 0; k < 8; k++) r = (r & 0x80000000) != 0 ? (r << 1) ^ 0x04C11DB7 : r << 1;
            t[i] = r;
        }
        return t;
    }
}
