package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.Stanza;

import java.util.*;
import java.util.stream.Collectors;

/** A call stanza for the log, in the words of the Go connector (stanzaShape, relaySummary): kinds, attributes and relays; no phone number, no key, nothing of the content. */
final class Shape {
    private Shape() {}

    static void log(Out log, Stanza stanza, boolean sent) {
        var what = stanza.streamChildren().findFirst().orElse(null);
        var id = what == null ? "" : what.getAttributeAsString("call-id", "");
        if (stanza.hasDescription("ack")) {
            var relay = stanza.streamChildren().filter(each -> each.hasDescription("relay")).findFirst().orElse(null);
            var error = stanza.getAttributeAsString("error", "");
            if (relay != null || !error.isEmpty()) log.note("calls: " + (relay == null ? "" : relay.getAttributeAsString("call-id", "")) + " <ack " + stanza.getAttributeAsString("type", "") + ">" + (error.isEmpty() ? "" : " error " + error) + relays(relay));
            return;
        }
        if (what == null) return;
        var out = new ArrayList<String>();
        if (!sent) for (var key : List.of("from", "platform", "version")) stanza.getAttributeAsString(key).ifPresent(value -> out.add(key + "=" + plain(value)));
        out.add("| " + what.description());
        for (var key : new TreeSet<>(what.attributes().keySet())) out.add(key + "=" + plain(what.getAttributeAsString(key, "?")));
        var inside = what.streamChildren().map(Stanza::description).limit(16).collect(Collectors.joining(","));
        if (!inside.isEmpty()) out.add("[" + inside + "]");
        log.note("calls: " + id + (sent ? " sent <" : " <") + what.description() + "> {" + String.join(" ", out) + "}" + relays(what.streamChildren().filter(each -> each.hasDescription("relay")).findFirst().orElse(null)));
    }

    private static String relays(Stanza relay) {
        if (relay == null) return "";
        var each = relay.streamChildren().filter(way -> way.hasDescription("te2")).map(way -> plain(way.getAttributeAsString("relay_name", "?")) + (way.hasAttribute("is_fna", "1") ? "(fna)" : "")
                + (way.getAttributeAsString("auth_token_id", "0").equals("0") ? "" : "(auth)") + (way.size() > 0 && way.toContentBytes().map(bytes -> bytes.length != 6).orElse(false) ? "(v6)" : "")).collect(Collectors.joining(" "));
        return " relays: " + (each.isEmpty() ? "none" : each) + relay.getAttributeAsString("peer_pid").map(peer -> " peer_pid=" + peer).orElse("");
    }

    private static String plain(String value) {
        if (value.contains("@s.whatsapp.net")) return "<pn>";
        return value.length() > 48 ? value.substring(0, 48) + "…" : value;
    }
}
