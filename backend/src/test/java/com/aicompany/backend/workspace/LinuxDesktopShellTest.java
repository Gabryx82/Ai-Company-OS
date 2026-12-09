package com.aicompany.backend.workspace;

import com.aicompany.backend.software.exception.LauncherUnavailableException;
import com.aicompany.backend.software.service.HostEnvironment;
import com.aicompany.backend.software.service.HostPlatform;
import com.aicompany.backend.workspace.desktop.LinuxDesktopShell;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * PHASE 38 (ADR-048): the file explorer's desktop on Linux. The Trash is the freedesktop
 * one ({@code ~/.local/share/Trash}, the Trash specification 1.0): an item goes to
 * {@code files/} with its {@code .trashinfo} in {@code info/} -- where it came from and
 * when -- so the desktop's own Trash restores it. Never deleted for good: what cannot be
 * moved or copied whole stays where it was. "Show in the file manager" asks the
 * freedesktop {@code FileManager1} service to show the item selected.
 */
@EnabledOnOs(OS.LINUX)
class LinuxDesktopShellTest {

    @TempDir
    Path root;

    private Path project;
    private Path trash;
    private final List<List<String>> waited = new ArrayList<>();
    private final List<List<String>> started = new ArrayList<>();
    private int busctlExit;

    @BeforeEach
    void machine() throws IOException {
        project = Files.createDirectories(root.resolve("Progetti/Il mio progetto"));
        trash = root.resolve("home/.local/share/Trash");
        Files.createDirectories(root.resolve("bin"));
        for (String tool : List.of("busctl", "xdg-open", "setsid")) {
            Path file = Files.writeString(root.resolve("bin").resolve(tool), "#!/bin/sh\n");
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    private LinuxDesktopShell shell(boolean launcher, LinuxDesktopShell.Mover mover) {
        HostEnvironment host = new HostEnvironment(Map.of("HOME", root.resolve("home").toString(),
                "PATH", root.resolve("bin").toString()), HostPlatform.LINUX, null, root.resolve("home"));
        LinuxDesktopShell.Commands commands = new LinuxDesktopShell.Commands() {
            @Override
            public int run(List<String> command, Duration timeout) {
                waited.add(command);
                return busctlExit;
            }

            @Override
            public void start(List<String> command) {
                started.add(command);
            }
        };
        return new LinuxDesktopShell(launcher, host, commands, mover);
    }

    private LinuxDesktopShell shell() {
        return shell(true, LinuxDesktopShell.Mover.ATOMIC);
    }

    @Test
    void aFileGoesToTheTrashWithWhereItCameFromAndWhen() throws IOException {
        Path file = Files.writeString(project.resolve("è appunti.txt"), "da ripristinare");

        shell().moveToRecycleBin(file);

        assertThat(file).doesNotExist();
        assertThat(trash.resolve("files/è appunti.txt")).hasContent("da ripristinare");
        List<String> info = Files.readAllLines(trash.resolve("info/è appunti.txt.trashinfo"), StandardCharsets.UTF_8);
        assertThat(info.getFirst()).isEqualTo("[Trash Info]");
        // The specification's escaping: as in a URL, the slashes kept.
        assertThat(info).contains("Path=" + root.toString().replace(" ", "%20")
                + "/Progetti/Il%20mio%20progetto/%C3%A8%20appunti.txt");
        assertThat(info.get(2)).matches("DeletionDate=\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}");
    }

    @Test
    void anItemWithANameAlreadyInTheTrashDoesNotReplaceIt() throws IOException {
        Path first = Files.writeString(project.resolve("note.md"), "prima");
        shell().moveToRecycleBin(first);
        Path second = Files.writeString(project.resolve("note.md"), "seconda");

        shell().moveToRecycleBin(second);

        assertThat(trash.resolve("files/note.md")).hasContent("prima");
        assertThat(trash.resolve("files/note.md.2")).hasContent("seconda");
        assertThat(trash.resolve("info/note.md.2.trashinfo")).exists();
    }

    @Test
    void aFolderGoesWholeAndALinkInsideItGoesAsALinkNotWhatItPointsAt() throws IOException {
        Path outside = Files.writeString(root.resolve("fuori.txt"), "resta");
        Path folder = Files.createDirectories(project.resolve("src/main"));
        Files.writeString(folder.resolve("App.java"), "class App {}");
        Files.createSymbolicLink(folder.resolve("link"), outside);

        shell().moveToRecycleBin(project.resolve("src"));

        assertThat(project.resolve("src")).doesNotExist();
        assertThat(trash.resolve("files/src/main/App.java")).hasContent("class App {}");
        assertThat(Files.isSymbolicLink(trash.resolve("files/src/main/link"))).isTrue();
        assertThat(outside).hasContent("resta");
    }

    /** The projects may live on another disk -- the Windows partition, on a machine with both: copied, then removed. */
    @Test
    void fromAnotherDiskAFolderIsCopiedIntoTheTrashThenRemoved() throws IOException {
        Path outside = Files.writeString(root.resolve("fuori.txt"), "resta");
        Path folder = Files.createDirectories(project.resolve("docs/adr"));
        Files.writeString(folder.resolve("ADR-001.md"), "# decisione");
        Files.createSymbolicLink(folder.resolve("link"), outside);

        shell(true, LinuxDesktopShell.Mover.COPY_ONLY).moveToRecycleBin(project.resolve("docs"));

        assertThat(project.resolve("docs")).doesNotExist();
        assertThat(trash.resolve("files/docs/adr/ADR-001.md")).hasContent("# decisione");
        assertThat(Files.isSymbolicLink(trash.resolve("files/docs/adr/link"))).isTrue();
        assertThat(outside).hasContent("resta");
        assertThat(trash.resolve("info/docs.trashinfo")).exists();
    }

    /** A copy that cannot finish leaves the item where it was, and nothing half-done in the Trash. */
    @Test
    void aCopyThatFailsLeavesTheItemWhereItWas() throws IOException {
        assumeFalse("root".equals(System.getProperty("user.name")), "root reads every file");
        Path folder = Files.createDirectories(project.resolve("segreti"));
        Path locked = Files.writeString(folder.resolve("chiuso.txt"), "non leggibile");
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assertThatThrownBy(() -> shell(true, LinuxDesktopShell.Mover.COPY_ONLY).moveToRecycleBin(folder))
                    .isInstanceOf(IOException.class);

            assertThat(locked).exists();
            assertThat(trash.resolve("files/segreti")).doesNotExist();
            assertThat(trash.resolve("info/segreti.trashinfo")).doesNotExist();
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rw-------"));
        }
    }

    @Test
    void theTrashItselfIsNotMovedToTheTrash() throws IOException {
        Path inTrash = Files.createDirectories(trash.resolve("files")).resolve("x");
        Files.writeString(inTrash, "x");

        assertThat(shell().recycleBinRefusal(inTrash)).isPresent();
        assertThat(shell().recycleBinRefusal(project)).isEmpty();
        assertThatThrownBy(() -> shell().moveToRecycleBin(inTrash)).isInstanceOf(IOException.class);
        assertThat(inTrash).exists();
    }

    @Test
    void showingAnItemAsksTheFileManagerToSelectIt() throws IOException {
        Path file = Files.writeString(project.resolve("it's here.md"), "x");

        shell().reveal(file);

        assertThat(waited).hasSize(1);
        assertThat(waited.getFirst()).containsExactly(root.resolve("bin/busctl").toString(), "--user", "call",
                "org.freedesktop.FileManager1", "/org/freedesktop/FileManager1", "org.freedesktop.FileManager1",
                "ShowItems", "as", "1", file.toUri().toASCIIString(), "s", "");
        assertThat(started).isEmpty();
    }

    /** No file manager answers: its folder opens -- a folder, never the file, which xdg-open would run. */
    @Test
    void withoutAFileManagerServiceTheFolderThatHoldsTheItemOpens() throws IOException {
        busctlExit = 1;
        Path file = Files.writeString(project.resolve("README.md"), "x");

        shell().reveal(file);

        assertThat(started).containsExactly(List.of(root.resolve("bin/setsid").toString(),
                root.resolve("bin/xdg-open").toString(), project.toString()));
    }

    @Test
    void withTheLauncherOffNothingOpens() {
        assertThatThrownBy(() -> shell(false, LinuxDesktopShell.Mover.ATOMIC).reveal(project))
                .isInstanceOf(LauncherUnavailableException.class);
        assertThat(waited).isEmpty();
    }

    @Test
    void itNamesItsOwnBinAndFileManager() {
        assertThat(shell().trashName()).isEqualTo("Cestino");
        assertThat(shell().fileManagerName()).isEqualTo("file manager");
        assertThat(Files.exists(trash, LinkOption.NOFOLLOW_LINKS)).isFalse();
    }
}
