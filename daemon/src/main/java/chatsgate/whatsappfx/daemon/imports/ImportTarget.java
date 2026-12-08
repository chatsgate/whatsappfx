package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.Ingest;
import chatsgate.whatsappfx.core.Journal;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.Jobs;
import com.arcadedb.database.Database;

import java.nio.file.Path;

/**
 * The number an import writes into: its key, journal, ingest, index and jobs, and where its attachments go ({@code mediaRoot},
 * then {@code folder}, the number's folder under it). A number of the running app, or a scratch one in a test.
 */
public final class ImportTarget {

    final String account, folder;
    final Journal journal;
    final Ingest ingest;
    final Database db;
    final Jobs jobs;
    final Path mediaRoot;

    public ImportTarget(String account, Journal journal, Ingest ingest, Database db, Jobs jobs, Path mediaRoot, String folder) {
        this.account = account;
        this.journal = journal;
        this.ingest = ingest;
        this.db = db;
        this.jobs = jobs;
        this.mediaRoot = mediaRoot;
        this.folder = folder;
    }

    static ImportTarget of(Hub hub) {
        return new ImportTarget(hub.account, hub.journal, hub.ingest, hub.index.db(), hub.jobs, hub.config.mediaRoot(), hub.driveFolder());
    }
}
