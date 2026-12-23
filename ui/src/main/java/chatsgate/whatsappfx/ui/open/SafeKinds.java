package chatsgate.whatsappfx.ui.open;

import module java.base;

/**
 * The kinds of file that open on a click (PRP 002G): documents, pictures, sound, video and archives. Anything else, a program or a
 * script above all, is only shown in its folder: a file someone sent must never start by itself. Decided by the name on disk, which is
 * what the system goes by; what the sender claimed counts for nothing.
 */
final class SafeKinds {

    static final Set<String> KINDS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "tif", "tiff", "heic", "heif", "avif",
            "mp4", "m4v", "mov", "webm", "mkv", "3gp", "avi",
            "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "amr",
            "pdf", "txt", "log", "md", "csv", "tsv", "json", "xml", "srt", "vtt", "ics", "vcf", "epub",
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "psd", "ai",
            "zip", "7z", "rar", "gz", "tar");

    private SafeKinds() {}

    static boolean opens(Path file) {
        return KINDS.contains(Opener.extension(file));
    }
}
