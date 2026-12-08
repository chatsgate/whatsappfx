package chatsgate.whatsappfx.daemon.imports;

import datapotter.datahelper.Data;

/** What {@code whatsappcli import-backup} asks for: which backup, what to do with its files, and how much of it. */
@Data
public final class ImportRequest extends ImportRequest_A {

    /** The backup: a folder holding msgstore.db (or db/ or Databases/ with it), or msgstore.db itself; absolute. */
    String from;
    /** copy: into the attachments folder, named like every other attachment; link: point at the file where it is; none. */
    String media = "copy";
    /** Only messages from this day on (YYYY-MM-DD) or unix seconds; null for all. */
    String since;
    /** The backup's own phone number (digits), so its own messages carry it; else the archive's number, when it has one. */
    String number;
    /** Read the backup and count what it would bring, writing nothing. */
    boolean dryRun;
    /** Allow the import into a number linked to WhatsApp (only right for a backup of that same number). */
    boolean intoLinked;
}
