package chatsgate.whatsappfx.ui;

import org.junit.jupiter.api.Test;

import module java.base;

import static org.junit.jupiter.api.Assertions.*;

class DevBuildTest {

    @Test
    void onlyAPlainLocalBuildIsADevBuild() {
        assertTrue(DevBuild.is("whatsappfx-dev", "1.0", null));
        assertFalse(DevBuild.is("whatsappfx-release", "1.0", null));
        assertFalse(DevBuild.is("whatsappfx-dev", "0.3.5", null));
        assertFalse(DevBuild.is("whatsappfx-dev", "1.0", "https://example.org/app.jar"));
        assertFalse(DevBuild.is(null, null, null));
    }

    @Test
    void releaseScriptsMarkTheirBuilds() throws Exception {
        for (var script : List.of("../release.ps1", "../ci/mac-build.sh"))
            assertTrue(Files.readString(Path.of(script)).contains("-Dwa.build.kind=release"), script);
        assertTrue(Files.readString(Path.of("pom.xml")).contains("<Implementation-Title>whatsappfx-${wa.build.kind}</Implementation-Title>"));
        assertTrue(Files.readString(Path.of("../pom.xml")).contains("<wa.build.kind>dev</wa.build.kind>"));
    }

    @Test
    void hoursDefaultToFourAndStopAtTwelve() {
        assertEquals(4, DevBuild.hours(List.of("--cli-open")));
        assertEquals(2, DevBuild.hours(List.of("--background", "--cli-open=2")));
        assertEquals(12, DevBuild.hours(List.of("--cli-open=99")));
        assertEquals(0, DevBuild.hours(List.of("--cli-open=0")));
        assertEquals(0, DevBuild.hours(List.of("--cli-open=x")));
        assertEquals(0, DevBuild.hours(List.of("--cli-opened")));
        assertFalse(DevBuild.asked(List.of("--cli-opened")));
    }
}
