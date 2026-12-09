package com.aicompany.backend.software.detect;

import com.aicompany.backend.software.model.LaunchKind;
import com.aicompany.backend.software.model.Software;
import com.aicompany.backend.software.model.SoftwareCategory;
import com.aicompany.backend.software.model.SoftwareDefinition;
import com.aicompany.backend.software.service.HostPlatform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PHASE 38 (ADR-048): the Software Hub on Linux. Before, every desktop entry was
 * {@code UNKNOWN} there -- "detection is not possible where the control plane runs" --
 * because detection knew only Windows paths and the Start menu. On Linux an entry is
 * found by its Linux executable on the PATH, or by its freedesktop application entry
 * (Linux's Start menu), or -- for the ones that name a plain command, like
 * {@code docker start open-webui} -- by that same command.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class LinuxSoftwareDetectionTest {

    @TempDir
    Path root;

    private Path bin;
    private Path systemApps;
    private Path userApps;
    private Map<String, String> environment;

    @BeforeEach
    void machine() throws IOException {
        bin = Files.createDirectories(root.resolve("bin"));
        systemApps = Files.createDirectories(root.resolve("usr/share/applications"));
        userApps = Files.createDirectories(root.resolve("home/.local/share/applications"));
        environment = Map.of("PATH", bin.toString(), "HOME", root.resolve("home").toString(),
                "XDG_DATA_DIRS", root.resolve("usr/local/share") + ":" + root.resolve("usr/share"));
    }

    private HostSoftwareDetector linux() {
        return new HostSoftwareDetector(environment, HostPlatform.LINUX, Clock.systemUTC());
    }

    @Test
    void aProgramOnThePathIsInstalledWithItsExecutable() throws IOException {
        Path code = executable("code");

        Detection found = linux().detect(desktop("vscode", "%LOCALAPPDATA%\\Programs\\Microsoft VS Code\\Code.exe",
                "code", null));

        assertThat(found.availability()).isEqualTo(Availability.INSTALLED);
        assertThat(found.executable()).isEqualTo(code);
    }

    @Test
    void aProgramKnownOnlyByItsApplicationEntryIsInstalledWithoutAnExecutable() throws IOException {
        Files.writeString(systemApps.resolve("com.anthropic.Claude.desktop"),
                "[Desktop Entry]\nType=Application\nName=Claude\nExec=claude-desktop %U\n");

        Detection found = linux().detect(desktop("claude", null, null, "com.anthropic.Claude"));

        assertThat(found.availability()).isEqualTo(Availability.INSTALLED);
        assertThat(found.executable()).isNull();
        assertThat(found.detail()).contains("com.anthropic.Claude");
    }

    /** The freedesktop rule: the user's entry hides the system's, and a hidden entry is no application. */
    @Test
    void anApplicationEntryTheUserHidIsNotAnApplication() throws IOException {
        Files.writeString(systemApps.resolve("drawio.desktop"), "[Desktop Entry]\nType=Application\nName=draw.io\nExec=drawio\n");
        Files.writeString(userApps.resolve("drawio.desktop"), "[Desktop Entry]\nHidden=true\n");

        assertThat(linux().detect(desktop("drawio", null, null, "drawio")).availability())
                .isEqualTo(Availability.NOT_INSTALLED);
    }

    @Test
    void aWindowsPathIsNotLookedForOnLinuxAndWhatIsMissingIsNotInstalledNotUnknown() {
        Detection found = linux().detect(desktop("notepad", "%ProgramFiles%\\Notepad++\\notepad++.exe", null, null));

        assertThat(found.availability()).isEqualTo(Availability.NOT_INSTALLED);
    }

    @Test
    void aPlainCommandTheCatalogNamesForWindowsIsTheSameCommandOnLinux() throws IOException {
        Path docker = executable("docker");
        Software openWebUi = new Software("open-webui", new SoftwareDefinition("Open WebUI", SoftwareCategory.AI_LOCAL,
                "chat", null, List.of(), List.of(), LaunchKind.LOCAL_SERVICE, null, "docker", List.of("start", "open-webui"),
                false, null, "http://127.0.0.1:9", "http://127.0.0.1:9/health", false, null, false, null, null, null, null,
                true, List.of(), List.of()));

        Detection found = linux().detect(openWebUi);

        assertThat(found.availability()).isEqualTo(Availability.STOPPED);
        assertThat(found.executable()).isEqualTo(docker);
    }

    @Test
    void anAbsoluteLinuxPathWithAPlaceholderIsResolvedOnDisk() throws IOException {
        Path script = Files.createDirectories(root.resolve("home/Omniverse")).resolve("start.sh");
        Files.writeString(script, "#!/bin/sh\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));

        Detection found = linux().detect(desktop("omniverse", null, "%HOME%/Omniverse/start.sh", null));

        assertThat(found.availability()).isEqualTo(Availability.INSTALLED);
        assertThat(found.executable()).isEqualTo(script);
    }

    /** A versioned folder on Linux, as on Windows: the newest one in name order. */
    @Test
    void aWildcardInALinuxPathFindsTheNewestFolder() throws IOException {
        for (String version : List.of("idea-2025.2", "idea-2025.3")) {
            Path launcher = Files.createDirectories(root.resolve("home/apps").resolve(version).resolve("bin")).resolve("idea.sh");
            Files.writeString(launcher, "#!/bin/sh\n");
            Files.setPosixFilePermissions(launcher, PosixFilePermissions.fromString("rwxr-xr-x"));
        }

        Detection found = linux().detect(desktop("idea", null, "%HOME%/apps/idea-*/bin/idea.sh", null));

        assertThat(found.executable()).isEqualTo(root.resolve("home/apps/idea-2025.3/bin/idea.sh"));
    }

    @Test
    void aCommandLineToolIsFoundAsNamedAndOnlyIfItCanRun() throws IOException {
        executable("claude");
        Files.createFile(bin.resolve("opencode"));
        Software claude = cli("claude");
        Software opencode = cli("opencode");

        assertThat(linux().detect(claude).availability()).isEqualTo(Availability.INSTALLED);
        assertThat(linux().detect(opencode).availability()).isEqualTo(Availability.NOT_INSTALLED);
    }

    /** Elsewhere -- neither Windows nor Linux -- detection still says it cannot tell. */
    @Test
    void onAnotherSystemDetectionStillCannotTell() throws IOException {
        executable("code");
        HostSoftwareDetector other = new HostSoftwareDetector(environment, HostPlatform.OTHER, Clock.systemUTC());

        assertThat(other.detect(desktop("vscode", "C:\\Code.exe", "code", null)).availability())
                .isEqualTo(Availability.UNKNOWN);
    }

    // --- helpers -------------------------------------------------------------------------

    private Path executable(String name) throws IOException {
        Path file = bin.resolve(name);
        Files.writeString(file, "#!/bin/sh\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        return file;
    }

    private static Software desktop(String key, String windowsExecutable, String linuxExecutable, String desktopId) {
        return new Software(key, new SoftwareDefinition(key, SoftwareCategory.IDE, "test", null, List.of(), List.of(),
                LaunchKind.DESKTOP, null, windowsExecutable, List.of(), false, null, null, null, false, null, false, null,
                null, null, null, true, List.of(), List.of(), linuxExecutable, List.of(), desktopId));
    }

    private static Software cli(String command) {
        return new Software(command, new SoftwareDefinition(command, SoftwareCategory.AI_LOCAL, "test", null, List.of(),
                List.of(), LaunchKind.CLI, null, null, List.of(), false, command, null, null, false, null, false, null,
                null, null, null, true, List.of(), List.of()));
    }
}
