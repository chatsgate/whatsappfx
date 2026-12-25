package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.Stanza;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;

/** How much goes to WhatsApp and comes from it, by kind, for the log: a program that asks too much is seen here first. Nothing of the content. */
final class Traffic {
    private static final int FIRST_MIN = Integer.getInteger("wfx.traffic", 5), EVERY_MIN = 60;
    private final Map<String, LongAdder> sent = new ConcurrentHashMap<>(), received = new ConcurrentHashMap<>();

    private final ScheduledExecutorService clock = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("traffic").factory());
    private final Out out;

    Traffic(Out out) {
        this.out = out;
        clock.schedule(() -> tell(FIRST_MIN), FIRST_MIN, TimeUnit.MINUTES);
        clock.scheduleAtFixedRate(() -> tell(EVERY_MIN), FIRST_MIN + EVERY_MIN, EVERY_MIN, TimeUnit.MINUTES);
    }

    void close() { clock.shutdownNow(); }

    void sent(Stanza stanza) { count(sent, stanza); }

    void received(Stanza stanza) { count(received, stanza); }

    private static void count(Map<String, LongAdder> into, Stanza stanza) {
        var kind = stanza.description();
        if (kind.equals("iq")) kind += ":" + stanza.getAttributeAsString("xmlns", stanza.getAttributeAsString("type", "?"));
        else if (kind.equals("call")) kind += ":" + stanza.streamChildren().findFirst().map(Stanza::description).orElse("?");
        else if (kind.equals("notification")) kind += ":" + stanza.getAttributeAsString("type", "?");
        into.computeIfAbsent(kind, _ -> new LongAdder()).increment();
    }

    private void tell(int minutes) { out.note("traffic of " + minutes + " min: sent " + take(sent) + "; received " + take(received)); }

    private static String take(Map<String, LongAdder> from) {
        var counts = new TreeMap<String, Long>();
        from.forEach((kind, count) -> counts.put(kind, count.sumThenReset()));
        var said = counts.entrySet().stream().filter(each -> each.getValue() > 0).sorted(Map.Entry.<String, Long>comparingByValue().reversed()).map(each -> each.getValue() + " " + each.getKey()).collect(Collectors.joining(", "));
        return said.isEmpty() ? "nothing" : said;
    }
}
