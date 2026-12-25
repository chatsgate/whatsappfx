package chatsgate.whatsappfx.wire;

import module java.base;

/**
 * Renames a file that was written a moment ago. Windows refuses to replace a file while another program (a virus scanner, the search
 * index) still looks at it, which passes within milliseconds, so the rename is tried again for a while before it counts as failed.
 */
public final class PatientMove {

    static final long LIMIT_MS = 5_000, FIRST_PAUSE_MS = 5, LONGEST_PAUSE_MS = 100;

    private PatientMove() {}

    public static void move(Path from, Path to, CopyOption... options) throws IOException { move(LIMIT_MS, from, to, options); }

    static void move(long limitMs, Path from, Path to, CopyOption... options) throws IOException {
        var end = System.nanoTime() + limitMs * 1_000_000;
        for (var pause = FIRST_PAUSE_MS; ; pause = Math.min(pause * 2, LONGEST_PAUSE_MS)) {
            try {
                Files.move(from, to, options);
                return;
            } catch (IOException e) {
                if (!held(e) || System.nanoTime() > end) throw e;
                try {
                    Thread.sleep(pause);
                } catch (InterruptedException i) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    /** "Access denied" when the target is held; when the source is, a plain FileSystemException. */
    static boolean held(IOException e) { return e instanceof AccessDeniedException || e.getClass() == FileSystemException.class; }
}
