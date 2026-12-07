package chatsgate.whatsappfx.ui.chat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

/** PRP 0019: the downloads behind Show pictures, with a fake source and a single thread standing in for the FX thread. */
class PicRunTest {

    static final long CAP = 50L * 1024 * 1024;
    final ExecutorService fx = Executors.newSingleThreadExecutor();
    final List<Pic> got = new CopyOnWriteArrayList<>();
    final AtomicInteger calls = new AtomicInteger(), now = new AtomicInteger(), most = new AtomicInteger();

    @AfterEach
    void down() { fx.shutdownNow(); }

    static Pic pic(String id, String kind) {
        return new Pic().id(id).kind(kind).chat("c@s.whatsapp.net").size(100_000);
    }

    /** a*: a file after a moment; gone*: WhatsApp no longer has it; bad*: fails; slow*: waits until interrupted. */
    PicSource fake(String stop) {
        return new PicSource() {
            @Override public Path fetch(Pic p) throws Exception {
                calls.incrementAndGet();
                most.accumulateAndGet(now.incrementAndGet(), Math::max);
                try {
                    if (p.id().startsWith("slow")) Thread.sleep(60_000);
                    Thread.sleep(80);
                    if (p.id().startsWith("gone")) throw new PicGone();
                    if (p.id().startsWith("bad")) throw new IllegalStateException("could not be downloaded (failed)");
                    return Path.of("C:/scratch/" + p.id() + ".jpg");
                } finally { now.decrementAndGet(); }
            }
            @Override public String stop(String jid) { return stop; }
        };
    }

    PicRun run(PicSource s) throws Exception {
        return on(() -> { var r = new PicRun(s, fx); r.got = got::add; return r; });
    }

    <T> T on(Callable<T> c) throws Exception { return fx.submit(c).get(10, TimeUnit.SECONDS); }

    void until(PicRun r, BooleanSupplier ok) throws Exception {
        for (var i = 0; i < 200 && !on(ok::getAsBoolean); i++) Thread.sleep(25);
        assertTrue(on(ok::getAsBoolean), "timed out");
    }

    @Test
    void whatIsFetched() {
        assertTrue(PicRun.fetchable(pic("a", "image"), CAP));
        assertTrue(PicRun.fetchable(pic("s", "sticker").size(0), CAP));
        assertFalse(PicRun.fetchable(pic("v", "video"), CAP), "videos are left as they are");
        assertFalse(PicRun.fetchable(pic("d", "document"), CAP));
        assertFalse(PicRun.fetchable(pic("f", "image").file("x.jpg"), CAP), "already here");
        assertFalse(PicRun.fetchable(pic("e", "image").state("expired"), CAP), "gone from WhatsApp");
        assertTrue(PicRun.fetchable(pic("e", "image").state("failed"), CAP), "a failed one may be tried again");
        assertFalse(PicRun.fetchable(pic("big", "image").size(CAP + 1), CAP), "over the limit of Settings");
        assertTrue(PicRun.fetchable(pic("big", "image").size(CAP + 1), 0), "no limit set");
    }

    @Test
    void fetchesAFewAtATimeAndMarksWhatFailed() throws Exception {
        var r = run(fake(null));
        var pics = List.of(pic("a1", "image"), pic("a2", "image"), pic("a3", "sticker"), pic("a4", "image"), pic("gone1", "image"), pic("bad1", "image"), pic("a5", "image"));
        on(() -> { r.start("c@s.whatsapp.net", pics); return null; });
        until(r, () -> !r.running());
        assertEquals(7, r.total);
        assertEquals(5, r.done);
        assertEquals(1, r.gone);
        assertEquals(1, r.failed);
        assertTrue(most.get() <= PicRun.AT_ONCE && most.get() >= 2, "at most " + PicRun.AT_ONCE + " at once, saw " + most.get());
        assertEquals(7, got.size());
        assertEquals("C:/scratch/a3.jpg".replace('/', File.separatorChar), got.stream().filter(p -> p.id().equals("a3")).findFirst().orElseThrow().file());
        assertEquals("expired", got.stream().filter(p -> p.id().equals("gone1")).findFirst().orElseThrow().state());
        assertEquals("failed", got.stream().filter(p -> p.id().equals("bad1")).findFirst().orElseThrow().state());
        assertNull(pics.get(0).file(), "the messages' own pictures are not changed, copies come back");
    }

    @Test
    void aStopFetchesNothingAndSaysWhy() throws Exception {
        var r = run(fake("WhatsApp is not connected"));
        on(() -> { r.start("c@s.whatsapp.net", List.of(pic("a1", "image"), pic("a2", "image"))); return null; });
        until(r, () -> !r.running());
        assertEquals(0, calls.get());
        assertEquals("WhatsApp is not connected", r.stopped);
        assertEquals(0, r.total);
        assertTrue(got.isEmpty());
        assertEquals("Pictures not downloaded: WhatsApp is not connected", ShowPictures.summary(r));
    }

    @Test
    void cancelStartsNothingMore() throws Exception {
        var r = run(fake(null));
        var pics = new ArrayList<Pic>();
        for (var i = 0; i < 8; i++) pics.add(pic("slow" + i, "image"));
        on(() -> { r.start("c@s.whatsapp.net", pics); return null; });
        for (var i = 0; i < 200 && now.get() < PicRun.AT_ONCE; i++) Thread.sleep(25);
        assertEquals(PicRun.AT_ONCE, now.get());
        on(() -> { r.cancel(); return null; });
        assertFalse(on(r::running));
        for (var i = 0; i < 200 && now.get() > 0; i++) Thread.sleep(25);
        Thread.sleep(200);
        assertEquals(0, now.get(), "the ones under way were interrupted");
        assertEquals(PicRun.AT_ONCE, calls.get(), "none started after the stop");
        assertTrue(got.isEmpty(), "an interrupted one is not marked failed");
    }

    @Test
    void aSecondAskAddsOnlyNewOnes() throws Exception {
        var r = run(fake(null));
        on(() -> { r.start("c@s.whatsapp.net", List.of(pic("a1", "image"), pic("a2", "image"))); r.start("c@s.whatsapp.net", List.of(pic("a2", "image"), pic("a3", "image"))); return null; });
        until(r, () -> !r.running());
        assertEquals(3, r.total);
        assertEquals(3, r.done);
        assertEquals(3, calls.get());
        assertEquals("3 pictures shown", ShowPictures.summary(r));
    }
}
