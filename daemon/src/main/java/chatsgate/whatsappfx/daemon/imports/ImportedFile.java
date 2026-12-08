package chatsgate.whatsappfx.daemon.imports;

import datapotter.datahelper.Data;

/** Where an imported attachment now is, its SHA-256 when it was copied (null when linked or already there), and the bytes copied. */
@Data
public final class ImportedFile extends ImportedFile_A {

    String path;
    String sha256;
    long copied;
}
