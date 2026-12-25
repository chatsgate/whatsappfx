package chatsgate.whatsappfx.android;

import module java.base;

/** Finds the file that a row names, under the folder that holds Media. */
final class MediaFinder {
    private final String base;
    private final Map<Path, List<String>> folders = new HashMap<>();

    MediaFinder(String base) { this.base = base; }

    /** "" when it is not there. Google Drive adds an extension to a file that has none, so a file of the same name plus an extension counts too. */
    String find(String named) {
        var text = named.replace('\\', '/');
        var from = text.indexOf("Media/");
        if (base.isEmpty() || from < 0) return "";
        try {
            var file = Path.of(base).resolve(text.substring(from)).normalize();
            if (!file.startsWith(Path.of(base).normalize())) return ""; // a name that leads out of the backup
            if (Files.isRegularFile(file)) return file.toString();
            var name = file.getFileName() + ".";
            return folders.computeIfAbsent(file.getParent(), MediaFinder::files).stream().filter(each -> each.startsWith(name)).findFirst().map(each -> file.resolveSibling(each).toString()).orElse("");
        } catch (InvalidPathException odd) {
            return "";
        }
    }

    private static List<String> files(Path folder) {
        try (var files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).map(each -> each.getFileName().toString()).sorted().toList();
        } catch (IOException none) {
            return List.of();
        }
    }
}
