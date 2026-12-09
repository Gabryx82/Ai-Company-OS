package com.aicompany.backend.software.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class HostEnvironmentTest {

    @Test
    void findsATerminalInstalledOnThePath(@TempDir Path root) throws IOException {
        Path elsewhere = Files.createDirectories(root.resolve("Terminal"));
        Files.createFile(elsewhere.resolve("wt.exe"));
        String path = root.resolve("nothing-here") + File.pathSeparator + elsewhere;

        assertThat(HostEnvironment.findWindowsTerminal(Map.of("LOCALAPPDATA", root.resolve("Local").toString(), "Path", path)))
                .contains(elsewhere.resolve("wt.exe"));
    }

    /** Windows only: the alias location is a Windows path template, backslashes and all. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void prefersTheStoreAliasOverThePath(@TempDir Path root) throws IOException {
        Path apps = Files.createDirectories(root.resolve("Local/Microsoft/WindowsApps"));
        Path elsewhere = Files.createDirectories(root.resolve("Terminal"));
        Files.createFile(elsewhere.resolve("wt.exe"));
        String path = elsewhere.toString();
        Files.createFile(apps.resolve("wt.exe"));
        assertThat(HostEnvironment.findWindowsTerminal(Map.of("LOCALAPPDATA", root.resolve("Local").toString(), "Path", path)))
                .contains(apps.resolve("wt.exe"));
    }

    @Test
    void noTerminalAnywhereIsNone(@TempDir Path root) {
        assertThat(HostEnvironment.findWindowsTerminal(Map.of("LOCALAPPDATA", root.toString(), "PATH", root.toString())))
                .isEmpty();
    }

    /** The regression itself: on a machine with the Store terminal, the alias Java cannot follow is found. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void theRealStoreAliasOnThisMachineCounts() {
        Path alias = Path.of(System.getenv("LOCALAPPDATA"), "Microsoft", "WindowsApps", "wt.exe");
        assumeTrue(Files.exists(alias, LinkOption.NOFOLLOW_LINKS), "Windows Terminal from the Store is not installed here");

        assertThat(HostEnvironment.current().terminal()).contains(alias);
    }

    // --- PHASE 38 (ADR-048): Linux --------------------------------------------------------------

    @Test
    void thePlatformComesFromTheOperatingSystemsName() {
        assertThat(HostPlatform.of("Windows 11")).isEqualTo(HostPlatform.WINDOWS);
        assertThat(HostPlatform.of("Linux")).isEqualTo(HostPlatform.LINUX);
        assertThat(HostPlatform.of("Mac OS X")).isEqualTo(HostPlatform.OTHER);
        assertThat(HostPlatform.OTHER.desktop()).isFalse();
        assertThat(HostPlatform.LINUX.desktop()).isTrue();
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void onLinuxTheTerminalIsTheOneTerminalNamesWhenItIsKnown(@TempDir Path root) throws IOException {
        Path bin = Files.createDirectories(root.resolve("bin"));
        executable(bin.resolve("xterm"));
        executable(bin.resolve("foot"));

        assertThat(HostEnvironment.findLinuxTerminal(Map.of("PATH", bin.toString(), "TERMINAL", "foot")))
                .contains(bin.resolve("foot"));
        // Not one this table knows: its flags are unknown, so the first known one on the PATH.
        assertThat(HostEnvironment.findLinuxTerminal(Map.of("PATH", bin.toString(), "TERMINAL", "my-term")))
                .contains(bin.resolve("foot"));
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void onLinuxXdgTerminalExecComesFirstAndAFileThatCannotRunIsNotATerminal(@TempDir Path root) throws IOException {
        Path bin = Files.createDirectories(root.resolve("bin"));
        executable(bin.resolve("xterm"));
        Files.createFile(bin.resolve("xdg-terminal-exec"));

        assertThat(HostEnvironment.findLinuxTerminal(Map.of("PATH", bin.toString()))).contains(bin.resolve("xterm"));

        Files.setPosixFilePermissions(bin.resolve("xdg-terminal-exec"),
                java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
        assertThat(HostEnvironment.findLinuxTerminal(Map.of("PATH", bin.toString())))
                .contains(bin.resolve("xdg-terminal-exec"));
    }

    @Test
    void eachTerminalIsToldTheFolderItsOwnWay(@TempDir Path root) {
        Path folder = root.resolve("project with space");
        HostEnvironment xdg = new HostEnvironment(Map.of(), HostPlatform.LINUX, Path.of("/usr/bin/xdg-terminal-exec"), root);
        HostEnvironment alacritty = new HostEnvironment(Map.of(), HostPlatform.LINUX, Path.of("/usr/bin/alacritty"), root);
        HostEnvironment windows = new HostEnvironment(Map.of(), HostPlatform.WINDOWS, Path.of("C:\\wt.exe"), root);

        assertThat(xdg.terminalCommand(folder)).contains(List.of("/usr/bin/xdg-terminal-exec", "--dir=" + folder));
        assertThat(alacritty.terminalCommand(folder))
                .contains(List.of("/usr/bin/alacritty", "--working-directory", folder.toString(), "-e"));
        assertThat(windows.terminalCommand(folder)).contains(List.of("C:\\wt.exe", "-d", folder.toString()));
        assertThat(new HostEnvironment(Map.of(), HostPlatform.LINUX, null, root).terminalCommand(folder)).isEmpty();
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void onLinuxACommandIsFoundAsNamedAndOnlyIfItRuns(@TempDir Path root) throws IOException {
        Path bin = Files.createDirectories(root.resolve("bin"));
        executable(bin.resolve("gtk-launch"));
        Files.createFile(bin.resolve("notes"));
        HostEnvironment host = new HostEnvironment(Map.of("PATH", bin.toString()), HostPlatform.LINUX, null, root);

        assertThat(host.command("gtk-launch")).contains(bin.resolve("gtk-launch"));
        assertThat(host.command("notes")).isEmpty();
        assertThat(host.command("../bin/gtk-launch")).isEmpty();
    }

    private static void executable(Path file) throws IOException {
        Files.createFile(file);
        Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    @Test
    void theTerminalIsNamedForTheConsole(@TempDir Path root) {
        assertThat(new HostEnvironment(Map.of(), HostPlatform.WINDOWS, Path.of("C:\\wt.exe"), root).terminalName())
                .contains("Windows Terminal");
        assertThat(new HostEnvironment(Map.of(), HostPlatform.LINUX, Path.of("/usr/bin/alacritty"), root).terminalName())
                .contains("Alacritty");
        assertThat(new HostEnvironment(Map.of(), HostPlatform.LINUX, Path.of("/usr/bin/xdg-terminal-exec"), root)
                .terminalName()).contains("Terminale predefinito");
        assertThat(new HostEnvironment(Map.of(), HostPlatform.LINUX, null, root).terminalName()).isEmpty();
    }

    @Test
    void messagesPointAtTheLocalSettingsFileTheWayEachSystemWritesIt() {
        assertThat(HostPlatform.WINDOWS.localEnvFile()).isEqualTo("%USERPROFILE%\\.aicos\\local.env");
        assertThat(HostPlatform.LINUX.localEnvFile()).isEqualTo("~/.aicos/local.env");
        assertThat(HostPlatform.OTHER.localEnvFile()).isEqualTo("%USERPROFILE%\\.aicos\\local.env");
    }
}
