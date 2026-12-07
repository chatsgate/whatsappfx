package chatsgate.whatsappfx.ui;

import datapotter.datahelper.Data;

/**
 * Which build is running, as {@link AppVersion#now()} reads it: started from its exe or not, a release (its jar fetched from a
 * release) or a development build, the version and update channel the exe was built with, the version of the app's exe file now
 * (newer than the running one after an update, until a restart), and the whatsappcli beside it. Paths are strings.
 */
@Data
public final class AppBuild extends AppBuild_A {

    boolean fromExe;
    boolean release;
    String version;
    String channel;
    String jarPath;
    String exe;
    String exeOnDisk;
    String cli;
    boolean cliPresent;
    String cliVersion;
}
