package chatsgate.whatsappfx.core;

import chatsgate.whatsappfx.wire.Paths2;

import java.util.ArrayList;
import java.util.List;

/**
 * How the connector is launched. The sync-shaping values here reach WhatsApp only in the pairing
 * payload, so changing them after a device is linked has no effect until it is unlinked and paired
 * again — they are recorded rather than tuned.
 */
public record ConnectorConfig(String accountId, String deviceName, boolean fullSync,
                              int syncDays, int quotaMb, boolean autoConnect, boolean calls) {

    public static ConnectorConfig of(String accountId, Config c) {
        return new ConnectorConfig(accountId, c.deviceName(), c.fullSync(),
                c.syncDays(), c.quotaMb(), true, "live".equals(c.callsMode()));
    }

    /** What the connector is told about this number, as the arguments of a program. */
    public List<String> args() {
        var c = new ArrayList<String>();
        c.add("--store");
        c.add(Paths2.sessionDb(accountId).toString());
        c.add("--spool");
        c.add(Paths2.spoolDir(accountId).toString());
        c.add("--device-name");
        c.add(deviceName);
        c.add("--full-sync=" + fullSync);
        c.add("--sync-days=" + syncDays);
        c.add("--quota-mb=" + quotaMb);
        c.add("--connect=" + autoConnect);
        // Off is the connector's own default, so the flag is written only to turn calls on.
        if (calls) c.add("--calls=live");
        return c;
    }
}
