package chatsgate.whatsappfx.ui;

import module java.base;

/**
 * Whether this is a developer's own build, the only kind that honours {@code --cli-open}. All three must hold, so a build made any other way
 * counts as a release: the jar's manifest says {@code whatsappfx-dev} (release.ps1 and ci/mac-build.sh pass {@code -Dwa.build.kind=release}),
 * its version is the pom's own (a release is always given {@code -Djrexe.version}), and the exe fetches no jar from a url.
 */
final class DevBuild {

    static final String FLAG = "--cli-open", TITLE = "whatsappfx-dev", POM_VERSION = "1.0";
    static final int DEFAULT_HOURS = 4, MAX_HOURS = 12;

    private DevBuild() {}

    static boolean running() {
        var p = DevBuild.class.getPackage();
        return is(p.getImplementationTitle(), p.getImplementationVersion(), AppVersion.prop(AppVersion.JAR_URL));
    }

    static boolean is(String title, String version, String jarUrl) {
        return TITLE.equals(title) && POM_VERSION.equals(version) && jarUrl == null;
    }

    static boolean asked(List<String> args) {
        return args.stream().anyMatch(a -> a.equals(FLAG) || a.startsWith(FLAG + "="));
    }

    /** The hours asked for, at most {@link #MAX_HOURS}; 0 when not asked or the value is not a positive whole number. */
    static int hours(List<String> args) {
        for (var a : args) {
            if (a.equals(FLAG)) return DEFAULT_HOURS;
            if (!a.startsWith(FLAG + "=")) continue;
            try { return Math.clamp(Integer.parseInt(a.substring(FLAG.length() + 1)), 0, MAX_HOURS); }
            catch (NumberFormatException e) { return 0; }
        }
        return 0;
    }
}
