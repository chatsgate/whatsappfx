package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.cobalt.Move;
import chatsgate.whatsappfx.wire.Paths2;

import module java.base;

/**
 * The way back to 0.3.16 and earlier, whose connector was written in Go: {@code whatsappfx give-back <session-bridge>}. Each number's login is written as that
 * version keeps it, without linking again; then that version is installed over this one. A login that was kept aside (.at-cobalt) is no way back: its keys are
 * out of date as soon as one message was read here. This version takes the logins over again when it is started again.
 */
public final class GiveBack {

    private GiveBack() {}

    /** What to tell the person, one line for each number; {@code failed} is set when one could not be given back. */
    public static List<String> run(Path bridge, AtomicBoolean failed) {
        if (!Files.isRegularFile(bridge)) {
            failed.set(true);
            return List.of("There is no program " + bridge + ". The release page of WhatsappFx 0.4.0 has it as session-bridge.");
        }
        var told = new ArrayList<String>();
        try (var folders = Files.list(Paths2.accountsDir())) {
            for (var id : folders.filter(Files::isDirectory).map(each -> each.getFileName().toString()).sorted().toList()) {
                var store = Paths2.sessionDb(id);
                if (!Move.isHere(store)) continue;
                try {
                    Move.back(bridge, store, KeyStore.keyHex());
                    told.add(id + ": given back");
                } catch (IOException | RuntimeException error) {
                    failed.set(true);
                    told.add(id + ": not given back, it stays with this version: " + error.getMessage());
                }
            }
        } catch (IOException none) {
            failed.set(true);
            told.add("The numbers could not be read: " + none.getMessage());
        }
        if (told.isEmpty()) told.add("No number's login is with this version.");
        else if (!failed.get()) told.add("Now install the earlier version, and do not start this one again before that: it would take the logins over once more.");
        return told;
    }
}
