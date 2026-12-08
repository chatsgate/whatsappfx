package chatsgate.whatsappfx.cli;

import chatsgate.whatsappfx.wire.DaemonClient;
import com.google.gson.JsonObject;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import module java.base;

import static chatsgate.whatsappfx.cli.Out.emit;

/** {@code whatsappcli import-backup}: a phone's WhatsApp backup read into one number of the app (an imported archive, normally). */
@Command(name = "import-backup", usageHelpWidth = 100,
        description = {
                "Read a phone's WhatsApp backup into the number given by --account, as a job, and keep its whole history",
                "searchable like any other: chats, messages, search, query, media. What is read: an Android WhatsApp or",
                "WhatsApp Business backup that is DECRYPTED (msgstore.db; wa.db and the Media folder beside it when there).",
                "An encrypted msgstore.db.crypt14/15 is refused: decrypt it first with the backup's 64-digit key.",
                "",
                "Import into an ARCHIVE, a number that is never linked: 'account-add --archive --title <name> --number <digits>'.",
                "Into a number linked to WhatsApp only with --into-linked, and only a backup of that same number.",
                "",
                "Each message keeps its WhatsApp id, time, sender, reply, reactions, edits and deletes, and is marked",
                "source=import. Nothing is announced, nothing is counted unread, nothing goes to WhatsApp, no network.",
                "Running it again writes nothing twice. System lines (joined, left, security code) are not imported.",
                "An attachment the backup holds is 'done'; one it does not hold is 'expired' (nothing can fetch it).",
                "From a Google Drive folder: read the database once first (or make the folder available offline),",
                "since SQLite reads a file that is not yet on this PC very slowly.",
                "Needs a CONTROL approval."
        })
final class ImportBackup implements Callable<Integer> {

    @Parameters(index = "0", paramLabel = "<backup>", description = "the backup folder (holding msgstore.db, or db\\ or Databases\\ with it, and Media\\), or msgstore.db itself")
    String from;

    @Option(names = "--media", defaultValue = "copy", paramLabel = "<copy|link|none>",
            description = "copy: each file into the attachments folder, named like every attachment (default); link: point at the file where it is in the backup, copying nothing; none")
    String media;

    @Option(names = "--since", paramLabel = "<YYYY-MM-DD>", description = "only messages from this day on")
    String since;

    @Option(names = "--number", paramLabel = "<digits>", description = "the backup's own phone number, so its own messages carry it; default: the archive's number")
    String number;

    @Option(names = "--dry-run", description = "read the backup and count what it would bring, writing nothing")
    boolean dryRun;

    @Option(names = "--into-linked", description = "allow a number linked to WhatsApp (only for a backup of that same number)")
    boolean intoLinked;

    @Option(names = "--wait", description = "follow the job until it ends (progress on stderr), then print it with its summary")
    boolean wait;

    @Override
    public Integer call() throws Exception {
        var path = Path.of(from).toAbsolutePath().normalize();
        if (!Files.exists(path)) throw new IllegalArgumentException("no such file or folder: " + path);
        var args = new LinkedHashMap<String, Object>();
        args.put("from", path.toString());
        args.put("media", media);
        if (since != null) args.put("since", since);
        if (number != null) args.put("number", number);
        if (dryRun) args.put("dryRun", true);
        if (intoLinked) args.put("intoLinked", true);
        var reply = Out.call("import.backup", args);
        if (!wait) {
            emit(reply, true);
            return 0;
        }
        return new WaCli().job(DaemonClient.GSON.fromJson(reply, JsonObject.class).get("job").getAsString(), true);
    }
}
