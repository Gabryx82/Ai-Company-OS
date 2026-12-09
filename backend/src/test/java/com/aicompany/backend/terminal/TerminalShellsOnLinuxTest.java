package com.aicompany.backend.terminal;

import com.aicompany.backend.api.RequestValidationException;
import com.aicompany.backend.software.service.HostEnvironment;
import com.aicompany.backend.software.service.HostPlatform;
import com.aicompany.backend.software.service.ProjectFolders;
import com.aicompany.backend.software.service.SoftwareService;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;

/**
 * PHASE 38 (ADR-048): the console's terminal on Linux. PowerShell is Windows' shell; on
 * Linux the terminal offers the operator's own -- {@code $SHELL}, as a terminal opened
 * from the desktop would start -- next to Claude Code and OpenCode, which are the same
 * on both systems.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class TerminalShellsOnLinuxTest {

    @TempDir
    Path root;

    private final SoftwareService software = mock(SoftwareService.class);
    private final ProjectFolders folders = mock(ProjectFolders.class);

    private TerminalTickets tickets(HostEnvironment host) {
        doThrow(new IllegalStateException("not in this test")).when(software).findByKey(anyString());
        return new TerminalTickets(software, folders, host, List.of());
    }

    @Test
    void onLinuxTheTerminalOffersTheOperatorsShellInsteadOfPowerShell() throws IOException {
        Path bash = executable("bash");
        HostEnvironment host = new HostEnvironment(Map.of("SHELL", bash.toString()), HostPlatform.LINUX, null, root);
        TerminalTickets tickets = tickets(host);

        List<TerminalTickets.ShellView> shells = tickets.shells();

        assertThat(shells).extracting(TerminalTickets.ShellView::key).containsExactly("shell", "claude-code", "opencode");
        assertThat(shells.getFirst().available()).isTrue();
        assertThat(shells.getFirst().name()).isEqualTo("Shell (bash)");
        assertThat(shells.getFirst().detail()).isEqualTo(bash.toString());
        assertThat(tickets.issue("shell", null, "admin").command()).containsExactly(bash.toString());
        assertThatThrownBy(() -> tickets.issue("powershell", null, "admin")).isInstanceOf(RequestValidationException.class);
    }

    /** {@code $SHELL} unset, or naming nothing that runs: the system's own shell, never a guess from a request. */
    @Test
    void withoutAShellThatRunsTheSystemsShellIsUsed() {
        HostEnvironment host = new HostEnvironment(Map.of("SHELL", root.resolve("missing").toString()), HostPlatform.LINUX,
                null, root);

        List<String> command = tickets(host).issue("shell", null, "admin").command();

        assertThat(command).hasSize(1);
        assertThat(command.getFirst()).isIn("/bin/bash", "/bin/sh");
    }

    @Test
    void onWindowsTheShellsAreWhatTheyWere() {
        HostEnvironment host = new HostEnvironment(Map.of(), HostPlatform.WINDOWS, null, root);

        assertThat(tickets(host).shells()).extracting(TerminalTickets.ShellView::key)
                .containsExactly("powershell", "claude-code", "opencode");
        assertThatThrownBy(() -> tickets(host).issue("shell", null, "admin")).isInstanceOf(RequestValidationException.class);
    }

    private Path executable(String name) throws IOException {
        Path file = Files.createDirectories(root.resolve("bin")).resolve(name);
        Files.writeString(file, "#!/bin/sh\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        return file;
    }
}
