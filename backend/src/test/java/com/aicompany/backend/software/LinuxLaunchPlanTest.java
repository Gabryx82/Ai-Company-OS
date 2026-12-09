package com.aicompany.backend.software;

import com.aicompany.backend.software.detect.Availability;
import com.aicompany.backend.software.detect.Detection;
import com.aicompany.backend.software.dto.SoftwareResponse;
import com.aicompany.backend.software.exception.SoftwareNotLaunchableException;
import com.aicompany.backend.software.launch.LaunchPlan;
import com.aicompany.backend.software.launch.ProcessSoftwareLauncher;
import com.aicompany.backend.software.model.LaunchKind;
import com.aicompany.backend.software.model.Software;
import com.aicompany.backend.software.model.SoftwareCategory;
import com.aicompany.backend.software.model.SoftwareDefinition;
import com.aicompany.backend.software.service.HostEnvironment;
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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * PHASE 38 (ADR-048): the command lines of the Software Hub on Linux. ADR-019's invariants
 * hold as on Windows -- the program is the catalog's, the only variable argument is a
 * folder (or a file of it) the control plane resolved, no shell -- with Linux's own tools
 * where Windows used {@code explorer.exe} and Windows Terminal: {@code gtk-launch} for an
 * application entry, a terminal emulator for a command-line tool, {@code xdg-open} for an
 * app's link.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class LinuxLaunchPlanTest {

    @TempDir
    Path root;

    private Path bin;
    private Path project;
    private Path terminal;
    private HostEnvironment host;

    @BeforeEach
    void machine() throws IOException {
        bin = Files.createDirectories(root.resolve("bin"));
        terminal = executable("xdg-terminal-exec");
        project = Files.createDirectories(root.resolve("projects/demo"));
        host = new HostEnvironment(Map.of("PATH", bin.toString(), "HOME", root.toString()), HostPlatform.LINUX,
                terminal, root);
    }

    @Test
    void aDesktopEntryRunsItsLinuxExecutableWithItsLinuxArguments() throws IOException {
        Path code = executable("code");
        Software vscode = entry(LaunchKind.DESKTOP, "%LOCALAPPDATA%\\Code.exe", List.of("--windows-only"), true, null,
                "code", List.of("--new-window"), null, List.of());

        LaunchPlan plan = LaunchPlan.of(vscode, installed(code), project, List.of(), host);

        assertThat(plan.command()).containsExactly(code.toString(), "--new-window", project.toString());
        assertThat(plan.workingDirectory()).isEqualTo(project);
    }

    @Test
    void anEntryThatNamesTheSameCommandForBothSystemsKeepsItsArguments() throws IOException {
        Path docker = executable("docker");
        Software openWebUi = entry(LaunchKind.LOCAL_SERVICE, "docker", List.of("start", "open-webui"), false, null, null,
                List.of(), null, List.of());

        LaunchPlan plan = LaunchPlan.of(openWebUi, new Detection(Availability.STOPPED, "down", docker), null, List.of(), host);

        assertThat(plan.command()).containsExactly(docker.toString(), "start", "open-webui");
    }

    @Test
    void anApplicationEntryOpensThroughGtkLaunchWithItsIdAndNothingElse() throws IOException {
        Path gtkLaunch = executable("gtk-launch");
        Software claude = entry(LaunchKind.DESKTOP, null, List.of(), false, null, null, List.of(), "com.anthropic.Claude",
                List.of());

        LaunchPlan plan = LaunchPlan.of(claude, Detection.of(Availability.INSTALLED, "Application entry"), null, List.of(),
                host);

        assertThat(plan.command()).containsExactly(gtkLaunch.toString(), "com.anthropic.Claude");
    }

    @Test
    void withoutGtkLaunchAnApplicationEntryIsNotLaunched() {
        Software claude = entry(LaunchKind.DESKTOP, null, List.of(), false, null, null, List.of(), "com.anthropic.Claude",
                List.of());

        assertThatThrownBy(() -> LaunchPlan.of(claude, Detection.of(Availability.INSTALLED, "Application entry"), null,
                List.of(), host)).isInstanceOf(SoftwareNotLaunchableException.class).hasMessageContaining("gtk-launch");
    }

    @Test
    void aCommandLineToolRunsInTheTerminalEmulatorInTheProjectFolder() throws IOException {
        Path claudeCli = executable("claude");
        Software claude = entry(LaunchKind.CLI, null, List.of(), false, "claude", null, List.of(), null, List.of());

        LaunchPlan plan = LaunchPlan.of(claude, installed(claudeCli), project,
                List.of("Esegui TASK-001 seguendo tasks/TASK-001.md"), host);

        assertThat(plan.command()).containsExactly(terminal.toString(), "--dir=" + project, "claude",
                "Esegui TASK-001 seguendo tasks/TASK-001.md");
        assertThat(plan.workingDirectory()).isEqualTo(project);
    }

    @Test
    void withoutATerminalEmulatorACommandLineToolIsNotLaunched() throws IOException {
        Path claudeCli = executable("claude");
        Software claude = entry(LaunchKind.CLI, null, List.of(), false, "claude", null, List.of(), null, List.of());
        HostEnvironment none = new HostEnvironment(host.variables(), HostPlatform.LINUX, null, root);

        assertThatThrownBy(() -> LaunchPlan.of(claude, installed(claudeCli), project, List.of(), none))
                .isInstanceOf(SoftwareNotLaunchableException.class).hasMessageContaining("terminal");
    }

    @Test
    void aFileGoesToTheLinuxExecutableWhereTheCatalogPutsIt() throws IOException {
        Path code = executable("code");
        Path file = Files.writeString(project.resolve("App.java"), "class App {}");
        Software vscode = entry(LaunchKind.DESKTOP, "%LOCALAPPDATA%\\Code.exe", List.of(), true, null, "code", List.of(),
                null, List.of("{folder}", "{file}"));

        LaunchPlan plan = LaunchPlan.forFile(vscode, installed(code), project, file, host);

        assertThat(plan.command()).containsExactly(code.toString(), project.toString(), file.toString());
        assertThat(LaunchPlan.takesAFile(vscode, installed(code))).isTrue();
    }

    /** An entry known on Linux only by its executable opens files too: the check of V41 now accepts it. */
    @Test
    void anEntryWithOnlyALinuxExecutableMayOpenFiles() {
        assertThat(LaunchPlan.fileArgumentsProblem(LaunchKind.DESKTOP, null, "code", List.of("{file}"))).isEmpty();
        assertThat(LaunchPlan.fileArgumentsProblem(LaunchKind.DESKTOP, null, null, List.of("{file}"))).isPresent();
    }

    @Test
    void aFileThatMayNotBeExecutedReceivesNoFile() throws IOException {
        Path notes = Files.writeString(bin.resolve("notes"), "plain text");
        Path file = Files.writeString(project.resolve("README.md"), "# demo");
        Software opener = entry(LaunchKind.DESKTOP, null, List.of(), false, null, "notes", List.of(), null,
                List.of("{file}"));

        assertThat(LaunchPlan.takesAFile(opener, installed(notes))).isFalse();
        assertThatThrownBy(() -> LaunchPlan.forFile(opener, installed(notes), project, file, host))
                .isInstanceOf(SoftwareNotLaunchableException.class);
    }

    @Test
    void anAppLinkOpensThroughXdgOpenOnTheFolderWithThePrompt() throws IOException {
        Path xdgOpen = executable("xdg-open");
        Software claude = entry(LaunchKind.DESKTOP, null, List.of(), false, null, "claude-desktop", List.of(),
                "com.anthropic.Claude", List.of());

        LaunchPlan plan = LaunchPlan.forLink(claude, Detection.of(Availability.INSTALLED, "Application entry"),
                "claude://code/new", project, "Leggi il pacchetto", host);

        assertThat(plan.command()).hasSize(2);
        assertThat(plan.command().getFirst()).isEqualTo(xdgOpen.toString());
        assertThat(plan.command().get(1)).startsWith("claude://code/new?folder=").contains("&q=Leggi%20il%20pacchetto");
    }

    @Test
    void theLauncherStartsProgramsOnLinuxAndSaysWhyNotElsewhere() {
        assertThat(new ProcessSoftwareLauncher(true, HostPlatform.LINUX).unavailable()).isEmpty();
        assertThat(new ProcessSoftwareLauncher(true, HostPlatform.OTHER).unavailable()).get().asString()
                .contains("Windows").contains("Linux");
        assertThat(new ProcessSoftwareLauncher(false, HostPlatform.LINUX).unavailable()).get().asString()
                .contains("aicos.launcher.enabled=false");
    }

    /** On Linux the program gets a session of its own: it outlives the control plane, as on Windows. */
    @Test
    void onLinuxAProgramStartsInASessionOfItsOwn() throws IOException {
        Path setsid = executable("setsid");
        LaunchPlan plan = new LaunchPlan(List.of("/usr/bin/code"), project, false, null);

        assertThat(new ProcessSoftwareLauncher(true, HostPlatform.LINUX, host).processCommand(plan))
                .containsExactly(setsid.toString(), "/usr/bin/code");
        assertThat(new ProcessSoftwareLauncher(true, HostPlatform.WINDOWS, host).processCommand(plan))
                .containsExactly("/usr/bin/code");
    }

    // --- helpers -------------------------------------------------------------------------

    private Path executable(String name) throws IOException {
        Path file = bin.resolve(name);
        Files.writeString(file, "#!/bin/sh\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        return file;
    }

    private static Detection installed(Path executable) {
        return new Detection(Availability.INSTALLED, null, executable);
    }

    @Test
    void aStoppedServiceKnownOnlyByItsApplicationEntryCanBeStartedOnLinux() {
        assumeTrue(HostPlatform.current() == HostPlatform.LINUX);
        Software service = entry(LaunchKind.LOCAL_SERVICE, null, List.of(), false, null, null, List.of(),
                "org.example.Service", List.of());

        assertThat(SoftwareResponse.from(service, new Detection(Availability.STOPPED, null, null)).launchable()).isTrue();
    }

    private static Software entry(LaunchKind kind, String windowsExecutable, List<String> windowsArgs, boolean openFolder,
                                  String cli, String linuxExecutable, List<String> linuxArgs, String desktopId,
                                  List<String> fileArgs) {
        return new Software("demo", new SoftwareDefinition("Demo", SoftwareCategory.IDE, "role", null, List.of(),
                List.of(), kind, null, windowsExecutable, windowsArgs, openFolder, cli,
                kind == LaunchKind.LOCAL_SERVICE ? "http://127.0.0.1:9" : null, null, false, null, false, null, null,
                null, null, true, fileArgs, List.of(), linuxExecutable, linuxArgs, desktopId));
    }
}
