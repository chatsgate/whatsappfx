package chatsgate.whatsappfx.daemon.timeline;

import module java.base;

/**
 * The ops of a chat folded per target message, in time order: a person's newer reaction replaces their older one and an empty one
 * takes it away; the newest edit wins; one delete is enough.
 */
public final class Effects {

    private Effects() {}

    public static Map<String, Effect> of(Collection<Op> ops) {
        var out = new HashMap<String, Effect>();
        var sorted = new ArrayList<>(ops);
        sorted.sort(Comparator.comparingLong(Op::ts));
        for (var op : sorted) {
            var e = out.computeIfAbsent(op.target(), k -> new Effect());
            switch (op.kind()) {
                case REACT -> react(e, op);
                case EDIT -> {
                    if (op.ts() < e.editTs()) continue;
                    e.text(op.text()).editTs(op.ts()).editFromMe(op.fromMe()).editActor(op.actor());
                }
                case REVOKE -> e.deleted(true).revokeFromMe(op.fromMe()).revokeActor(op.actor());
            }
        }
        return out;
    }

    static void react(Effect e, Op op) {
        var who = op.fromMe() ? "me" : String.valueOf(op.actor());
        var had = e.reactions().get(who);
        if (had != null && had.ts() > op.ts()) return;
        if (op.text() == null || op.text().isBlank()) e.reactions().remove(who);
        else e.reactions().put(who, new Reaction().emoji(op.text()).actor(who).fromMe(op.fromMe()).ts(op.ts()));
    }
}
