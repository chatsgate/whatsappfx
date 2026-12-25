package chatsgate.whatsappfx.cobalt;

import com.github.auties00.cobalt.stanza.model.*;
import com.github.auties00.cobalt.wire.core.jid.Jid;
import com.github.auties00.cobalt.wire.linked.contact.Contact;
import com.google.gson.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Stream;

/**
 * Groups and contacts (commands.go, group.go, resolve.go, userinfo.go). The server's answers are read here and not through Cobalt's group
 * classes, which leave out the phone number of a member.
 */
final class People {
    private static final Jid GROUPS = Jid.of("g.us"), SERVER = Jid.of("s.whatsapp.net");

    private final Session session;

    People(Session session) { this.session = session; }

    private Stanza ask(String xmlns, String type, Jid to, Stanza content) {
        var answer = session.linked().sendNode(new StanzaBuilder().description("iq").attribute("xmlns", xmlns).attribute("type", type).attribute("to", to).content(content));
        if (answer == null) throw new IllegalStateException("the connection was closed before an answer came");
        if ("error".equals(answer.getAttributeAsString("type", ""))) {
            var error = answer.getChild("error").orElse(answer);
            if (xmlns.equals("w:g2") && error.getAttributeAsString("code", "").equals("404")) throw new IllegalStateException("that group does not exist");
            throw new IllegalStateException("info query returned status " + error.getAttributeAsString("code", "?") + ": " + error.getAttributeAsString("text", ""));
        }
        return answer;
    }

    private static StanzaBuilder node(String name) { return new StanzaBuilder().description(name); }

    JsonArray groups() {
        var answer = ask("w:g2", "get", GROUPS, node("participating").content(node("participants").build(), node("description").build()).build());
        var list = new JsonArray();
        answer.getChild("groups").orElseThrow().streamChildren("group").forEach(group -> list.add(Out.of("jid", jid(group), "name", group.getAttributeAsString("subject", ""),
                "topic", topic(group), "created", group.getAttributeAsLong("creation", 0L), "participants", group.streamChildren("participant").count(),
                "isAnnounce", group.getChild("announcement").isPresent(), "owner", group.getAttributeAsString("creator", ""))));
        return list;
    }

    private static String jid(Stanza group) { return group.getAttributeAsString("id", "").replaceFirst("@.*", "") + "@g.us"; }

    private static String topic(Stanza group) {
        return group.getChild("description").flatMap(each -> each.getChild("body")).flatMap(Stanza::toContentBytes).map(bytes -> new String(bytes, StandardCharsets.UTF_8)).orElse("");
    }

    JsonObject group(Jid jid) {
        if (!jid.hasGroupOrCommunityServer()) throw new IllegalArgumentException(jid + " is not a group");
        var group = ask("w:g2", "get", jid, node("query").attribute("request", "interactive").build()).getChild("group").orElseThrow();
        var members = new JsonArray();
        var admin = false;
        for (var each : group.streamChildren("participant").toList()) {
            var who = each.getAttributeAsJid("jid").orElseThrow();
            var kind = each.getAttributeAsString("type", "");
            var row = Out.of("jid", who.toString(), "admin", kind.endsWith("admin"), "superAdmin", kind.equals("superadmin"));
            var phone = each.getAttributeAsJid("phone_number").or(() -> who.hasUserServer() ? Optional.of(who) : session.store().contactStore().findPhoneByLid(who));
            phone.ifPresent(number -> {
                row.addProperty("phone", number.user());
                contact(number).map(People::name).ifPresent(name -> row.addProperty("name", name));
            });
            if (Messages.isMe(session.store(), who) || phone.filter(number -> Messages.isMe(session.store(), number)).isPresent()) {
                row.addProperty("me", true);
                admin |= kind.endsWith("admin");
            }
            members.add(row);
        }
        var answer = Out.of("jid", jid(group), "name", group.getAttributeAsString("subject", ""), "topic", topic(group), "created", group.getAttributeAsLong("creation", 0L),
                "isAnnounce", group.getChild("announcement").isPresent(), "isLocked", group.getChild("locked").isPresent(), "iAmAdmin", admin);
        answer.add("members", members);
        return answer;
    }

    /** Adds or removes people; each has an answer of their own (0 is done, else WhatsApp's code). */
    JsonObject members(JsonObject args) {
        var action = Messages.text(args, "action");
        if (!action.equals("add") && !action.equals("remove")) throw new IllegalArgumentException("action must be add or remove");
        var group = Jid.of(Messages.text(args, "jid"));
        if (!group.hasGroupOrCommunityServer()) throw new IllegalArgumentException(group + " is not a group");
        var people = new ArrayList<>(strings(args, "jids").map(each -> Jid.of(each).toUserJid()).toList());
        var numbers = strings(args, "numbers").map(each -> each.strip().replaceFirst("^\\++", "")).filter(each -> !each.isEmpty()).toList();
        var missing = new JsonArray();
        if (!numbers.isEmpty()) {
            var users = numbers.stream().map(number -> node("user").content(node("contact").content("+" + number).build()).build()).toList();
            var query = node("usync").attribute("sid", UUID.randomUUID().toString()).attribute("mode", "query").attribute("last", "true").attribute("index", "0").attribute("context", "interactive")
                    .content(node("query").content(node("contact").build()).build(), node("list").content(users).build()).build();
            var found = ask("usync", "get", SERVER, query).getChild("usync").flatMap(each -> each.getChild("list")).orElseThrow().streamChildren("user").toList();
            for (var user : found) {
                var in = user.getChild("contact").filter(each -> "in".equals(each.getAttributeAsString("type", ""))).isPresent();
                var jid = user.getAttributeAsJid("jid").orElseThrow().toUserJid();
                if (in) people.add(jid);
                else missing.add("+" + jid.user());
            }
        }
        if (people.isEmpty()) throw new IllegalArgumentException("nobody to " + action + ": " + missing.size() + " number(s) are not on WhatsApp");
        var asked = people.stream().map(each -> node("participant").attribute("jid", each).build()).toList();
        var results = new JsonArray();
        ask("w:g2", "set", group, node(action).content(asked).build()).getChild(action).orElseThrow().streamChildren("participant").forEach(each -> {
            var jid = each.getAttributeAsJid("jid").orElseThrow();
            var row = Out.of("jid", jid.toString(), "error", each.getAttributeAsLong("error", 0L));
            each.getAttributeAsJid("phone_number").or(() -> jid.hasUserServer() ? Optional.of(jid) : Optional.empty()).ifPresent(phone -> row.addProperty("phone", phone.user()));
            results.add(row);
        });
        var answer = Out.of("results", results);
        if (!missing.isEmpty()) answer.add("notOnWhatsApp", missing);
        return answer;
    }

    JsonObject create(String name, JsonObject args) {
        var people = strings(args, "jids").map(each -> node("participant").attribute("jid", Jid.of(each).toUserJid()).build()).toList();
        if (name.isBlank() || people.isEmpty()) throw new IllegalArgumentException("a group needs a name and at least one other person");
        var content = new ArrayList<>(people);
        content.add(node("member_add_mode").content("all_member_add").build());
        content.add(node("member_share_group_history_mode").content("all_member_share").build());
        content.add(node("ephemeral").attribute("expiration", 0).build());
        var group = ask("w:g2", "set", GROUPS, node("create").attribute("subject", name).attribute("key", UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT)).content(content).build())
                .getChild("group").orElseThrow();
        return Out.of("jid", jid(group), "name", group.getAttributeAsString("subject", name), "members", group.streamChildren("participant").count());
    }

    JsonObject leave(Jid group) {
        if (!group.hasGroupOrCommunityServer()) throw new IllegalArgumentException(group + " is not a group");
        ask("w:g2", "set", GROUPS, node("leave").content(node("group").attribute("id", group).build()).build());
        return Out.of("left", group.toString());
    }

    private static Stream<String> strings(JsonObject args, String name) {
        return args.has(name) && args.get(name).isJsonArray() ? args.getAsJsonArray(name).asList().stream().map(JsonElement::getAsString) : Stream.empty();
    }

    private Optional<Contact> contact(Jid jid) { return session.store().contactStore().findContactByJid(jid.toUserJid()); }

    private static String name(Contact contact) {
        return Stream.of(contact.fullName(), contact.chosenName(), contact.shortName()).flatMap(Optional::stream).filter(each -> !each.isEmpty()).findFirst().orElse("");
    }

    JsonArray contacts() {
        var list = new JsonArray();
        var store = session.store().contactStore();
        var seen = new HashSet<String>();
        for (var each : store.contacts()) { // Cobalt keeps a person once; the app looks people up by either address
            var jid = each.jid().toUserJid();
            if (!jid.hasUserServer() && !jid.hasLidServer()) continue;
            var other = jid.hasUserServer() ? store.findLidByPhone(jid) : store.findPhoneByLid(jid);
            Stream.concat(Stream.of(jid), other.stream()).map(Jid::toString).filter(seen::add).forEach(address -> list.add(Out.of("jid", address,
                    "fullName", each.fullName().orElse(""), "firstName", each.shortName().orElse(""), "pushName", each.chosenName().orElse(""), "businessName", "")));
        }
        return list;
    }

    JsonArray resolve(JsonObject args) {
        var list = new JsonArray();
        strings(args, "jids").forEach(raw -> {
            Jid jid;
            try {
                jid = Jid.of(raw);
            } catch (RuntimeException unreadable) {
                return;
            }
            var row = Out.of("jid", raw);
            var phone = Messages.pn(session.store(), jid);
            if (!phone.isEmpty()) row.addProperty("pn", phone);
            if (jid.hasGroupOrCommunityServer()) {
                try {
                    row.add("name", group(jid).get("name"));
                } catch (RuntimeException notInIt) {
                    // the row stays without a name
                }
            } else {
                contact(phone.isEmpty() ? jid : Jid.of(phone)).ifPresent(each -> {
                    row.addProperty("name", name(each));
                    row.addProperty("pushName", each.chosenName().orElse(""));
                    row.addProperty("fullName", each.fullName().orElse(""));
                    row.addProperty("businessName", "");
                });
            }
            list.add(row);
        });
        return list;
    }

    JsonObject card(Jid asked) {
        var phone = Messages.pn(session.store(), asked);
        var jid = (phone.isEmpty() ? asked : Jid.of(phone)).toUserJid();
        var row = new JsonObject();
        if (jid.hasUserServer()) row.addProperty("phone", jid.user());
        contact(jid).ifPresent(each -> {
            row.addProperty("fullName", each.fullName().orElse(""));
            row.addProperty("pushName", each.chosenName().orElse(""));
            row.addProperty("businessName", "");
        });
        try {
            var query = node("usync").attribute("sid", UUID.randomUUID().toString()).attribute("mode", "full").attribute("last", "true").attribute("index", "0").attribute("context", "background")
                    .content(node("query").content(node("status").build()).build(), node("list").content(node("user").attribute("jid", jid).build()).build()).build();
            ask("usync", "get", SERVER, query).getChild("usync").flatMap(each -> each.getChild("list")).flatMap(each -> each.getChild("user")).ifPresent(user ->
                    row.addProperty("about", user.getChild("status").flatMap(Stanza::toContentBytes).map(bytes -> new String(bytes, StandardCharsets.UTF_8)).orElse("")));
        } catch (RuntimeException error) {
            row.addProperty("aboutError", String.valueOf(error.getMessage()));
        }
        return row;
    }
}
