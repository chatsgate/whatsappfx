package chatsgate.whatsappfx.daemon.imports;

import chatsgate.whatsappfx.core.MediaPlacer;
import com.google.gson.JsonObject;

import module java.base;

import static chatsgate.whatsappfx.core.Json.num;
import static chatsgate.whatsappfx.core.Json.obj;
import static chatsgate.whatsappfx.core.Json.str;

/**
 * An attachment the backup holds, filed: copied under the number's folder and named like every attachment (the message id in the
 * name), or linked where it lies, or left alone. A copy already there with the same size is kept, so a second run copies nothing.
 */
final class ImportMedia {

    static final List<String> MODES = List.of("copy", "link", "none");

    private ImportMedia() {}

    /** Null when there is nothing to file: no attachment, none in the backup, or media "none". */
    static ImportedFile place(ImportTarget t, String mode, JsonObject d, String chatName) throws IOException {
        var m = obj(d, "media");
        var from = m == null ? null : str(m, "importFrom");
        if (from == null || "none".equals(mode)) return null;
        var src = Path.of(from);
        if (!Files.isRegularFile(src)) return null;
        if ("link".equals(mode)) return new ImportedFile().path(from);
        var ts = num(d, "ts");
        var target = MediaPlacer.target(t.mediaRoot, t.folder, str(d, "chat"), chatName, str(d, "id"), ts == null ? 0 : ts,
                str(m, "filename"), str(m, "kind"));
        if (Files.isRegularFile(target) && Files.size(target) == Files.size(src)) return new ImportedFile().path(target.toString());
        Files.createDirectories(target.getParent());
        var part = target.resolveSibling(target.getFileName() + ".part");
        var sha = copy(src, part);
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return new ImportedFile().path(target.toString()).sha256(sha).copied(Files.size(target));
    }

    private static String copy(Path src, Path to) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = new DigestInputStream(Files.newInputStream(src), digest); var out = Files.newOutputStream(to)) {
                in.transferTo(out);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
