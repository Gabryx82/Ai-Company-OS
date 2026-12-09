package com.aicompany.backend.workspace.desktop;

import com.aicompany.backend.software.exception.LaunchFailedException;
import com.aicompany.backend.software.exception.LauncherUnavailableException;
import com.aicompany.backend.software.service.HostEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * PHASE 38 (ADR-048): the file explorer's desktop on Linux, by the freedesktop
 * specifications -- what Nautilus, Dolphin, Thunar and Omarchy's own file manager use.
 *
 * <p><strong>The Trash, never a delete.</strong> The home trash of the Trash
 * specification 1.0, {@code $XDG_DATA_HOME/Trash} (default {@code ~/.local/share/Trash}):
 * the item goes to {@code files/}, and {@code info/<name>.trashinfo} says where it came from
 * and when, so the desktop's Trash restores it. The name is reserved first, by creating the
 * info file exclusively, so two items with one name never replace each other
 * ({@code name}, {@code name.2}, …, as GLib does). On the same disk the item is renamed into
 * the Trash at once. From another disk -- the projects may live on the Windows partition --
 * it is copied whole, links as links, and only then removed; a copy that cannot finish is
 * taken back out of the Trash and the item stays where it was. The Trash is not written on
 * that other disk ({@code .Trash-<uid>} at its root, which the specification also allows):
 * on a disk Windows shares, that would be a folder Windows shows at the top of the drive.
 *
 * <p><strong>Showing an item</strong> asks the session's {@code org.freedesktop.FileManager1}
 * service to show it selected, through {@code busctl}: one argument per value, nothing to
 * quote. Without the service the folder that holds it opens with {@code xdg-open} -- a
 * folder, never the file, which would be opened with its program. It opens a window, so it
 * follows the launcher's switch (ADR-019 I6).
 */
public class LinuxDesktopShell implements DesktopShell {

    private static final Logger log = LoggerFactory.getLogger(LinuxDesktopShell.class);

    private static final DateTimeFormatter DELETION_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** The programs this shell runs: waited for, or started and left to the operator. Tests record them. */
    public interface Commands {
        /** Runs and waits; the exit code, or -1 when it did not finish in time. */
        int run(List<String> command, Duration timeout) throws IOException;

        /** Starts and does not wait. */
        void start(List<String> command) throws IOException;

        Commands SYSTEM = new Commands() {
            @Override
            public int run(List<String> command, Duration timeout) throws IOException {
                Process process = new ProcessBuilder(command)
                        .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")))
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
                try {
                    if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                        process.destroyForcibly();
                        return -1;
                    }
                    return process.exitValue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                    return -1;
                }
            }

            @Override
            public void start(List<String> command) throws IOException {
                new ProcessBuilder(command)
                        .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")))
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
            }
        };
    }

    /** How an item enters the Trash: renamed when the disk allows it, or always copied (tests of another disk). */
    public enum Mover {
        ATOMIC,
        COPY_ONLY
    }

    private final boolean launcherEnabled;
    private final HostEnvironment host;
    private final Commands commands;
    private final Mover mover;
    private final Path trash;

    public LinuxDesktopShell(boolean launcherEnabled, HostEnvironment host, Commands commands, Mover mover) {
        this.launcherEnabled = launcherEnabled;
        this.host = host;
        this.commands = commands;
        this.mover = mover;
        this.trash = homeTrash(host);
    }

    public LinuxDesktopShell(boolean launcherEnabled, HostEnvironment host) {
        this(launcherEnabled, host, Commands.SYSTEM, Mover.ATOMIC);
    }

    /** {@code $XDG_DATA_HOME/Trash}, by default {@code ~/.local/share/Trash}. */
    static Path homeTrash(HostEnvironment host) {
        String dataHome = host.variables().get("XDG_DATA_HOME");
        if (dataHome != null && dataHome.strip().startsWith("/")) {
            return Path.of(dataHome.strip(), "Trash");
        }
        String home = host.variables().get("HOME");
        Path base = home != null && home.strip().startsWith("/") ? Path.of(home.strip()) : host.home();
        return base.resolve(".local").resolve("share").resolve("Trash");
    }

    @Override
    public String trashName() {
        return "Cestino";
    }

    @Override
    public String fileManagerName() {
        return "file manager";
    }

    @Override
    public Optional<String> recycleBinRefusal(Path path) {
        Path target = path.toAbsolutePath().normalize();
        Path bin = trash.toAbsolutePath().normalize();
        if (target.startsWith(bin) || bin.startsWith(target)) {
            return Optional.of("«" + target.getFileName() + "» è il Cestino, o lo contiene: si svuota dal file manager.");
        }
        Path existing = bin;
        while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
            existing = existing.getParent();
        }
        if (existing == null || !Files.isDirectory(existing) || !Files.isWritable(existing)) {
            return Optional.of("Il Cestino (" + bin + ") non si può scrivere: niente viene eliminato da qui.");
        }
        return Optional.empty();
    }

    @Override
    public void moveToRecycleBin(Path path) throws IOException {
        Optional<String> refusal = recycleBinRefusal(path);
        if (refusal.isPresent()) {
            throw new IOException(refusal.get());
        }
        Path source = path.toAbsolutePath().normalize();
        Path files = Files.createDirectories(trash.resolve("files"));
        Path info = Files.createDirectories(trash.resolve("info"));
        String name = reserve(source, files, info);
        Path infoFile = info.resolve(name + ".trashinfo");
        Path target = files.resolve(name);
        try {
            if (mover == Mover.ATOMIC) {
                try {
                    Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
                    log.info("Moved to the Trash: {}", source.getFileName());
                    return;
                } catch (AtomicMoveNotSupportedException anotherDisk) {
                    // copied, below
                }
            }
            copyInto(source, target);
        } catch (IOException | RuntimeException failed) {
            removeQuietly(target);
            Files.deleteIfExists(infoFile);
            throw new IOException("Non è stato spostato nel Cestino: " + reason(failed)
                    + ". Resta dov'era; forse è aperto in un altro programma.", failed);
        }
        try {
            removeTree(source);
        } catch (IOException failed) {
            throw new IOException("È stato copiato nel Cestino, ma una parte resta nella cartella (" + reason(failed)
                    + "): forse è aperta in un altro programma.", failed);
        }
        log.info("Copied to the Trash from another disk, then removed: {}", source.getFileName());
    }

    /**
     * A name nothing in the Trash has, reserved by creating its info file exclusively -- the
     * specification's way of not racing another program that trashes at the same time.
     */
    private static String reserve(Path source, Path files, Path info) throws IOException {
        String base = source.getFileName().toString();
        String text = "[Trash Info]\nPath=" + escape(source.toString()) + "\nDeletionDate="
                + LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(DELETION_DATE) + "\n";
        for (int n = 1; n < 10_000; n++) {
            String name = n == 1 ? base : base + "." + n;
            if (Files.exists(files.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            try {
                Files.writeString(info.resolve(name + ".trashinfo"), text, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                return name;
            } catch (FileAlreadyExistsException taken) {
                // another item has it: the next number
            }
        }
        throw new IOException("Il Cestino ha già troppi elementi con il nome «" + base + "»");
    }

    /** The Trash specification's {@code Path}: the bytes of the path, escaped as in a URL, the slashes kept. */
    static String escape(String path) {
        StringBuilder out = new StringBuilder();
        for (byte b : path.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            boolean unreserved = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || "-_.!~*'()/".indexOf(c) >= 0;
            if (unreserved) {
                out.append((char) c);
            } else {
                out.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xf, 16)));
            }
        }
        return out.toString();
    }

    /** The whole item, links copied as links: what one points at is never read nor copied. */
    private static void copyInto(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            copyOne(source, target);
            return;
        }
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) throws IOException {
                Files.createDirectory(target.resolve(source.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                copyOne(file, target.resolve(source.relativize(file).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) throws IOException {
                throw failure;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                if (failure != null) {
                    throw failure;
                }
                Files.setLastModifiedTime(target.resolve(source.relativize(dir).toString()),
                        Files.getLastModifiedTime(dir, LinkOption.NOFOLLOW_LINKS));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** With {@code NOFOLLOW_LINKS} a link is copied as a link: what it points at is never read. */
    private static void copyOne(Path file, Path target) throws IOException {
        Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS);
    }

    /** Removes a file, a link or a folder with everything in it, never following a link. */
    private static void removeTree(Path path) throws IOException {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.deleteIfExists(path);
            return;
        }
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                if (failure != null) {
                    throw failure;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void removeQuietly(Path path) {
        try {
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                removeTree(path);
            }
        } catch (IOException e) {
            log.warn("A partial copy stays in the Trash: {} ({})", path, e.toString());
        }
    }

    private static String reason(Throwable failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }

    @Override
    public void reveal(Path path) {
        if (!launcherEnabled) {
            throw new LauncherUnavailableException(
                    "Opening the file manager is supported only with the launcher on (aicos.launcher.enabled)");
        }
        Path target = path.toAbsolutePath().normalize();
        Optional<Path> busctl = host.command("busctl");
        if (busctl.isPresent()) {
            List<String> showItems = List.of(busctl.get().toString(), "--user", "call", "org.freedesktop.FileManager1",
                    "/org/freedesktop/FileManager1", "org.freedesktop.FileManager1", "ShowItems", "as", "1",
                    target.toUri().toASCIIString(), "s", "");
            try {
                int exit = commands.run(showItems, Duration.ofSeconds(10));
                if (exit == 0) {
                    return;
                }
                log.warn("The file manager did not show {} (busctl exit {}): opening its folder", target.getFileName(), exit);
            } catch (IOException e) {
                log.warn("busctl did not run ({}): opening the folder of {}", e.toString(), target.getFileName());
            }
        }
        openFolder(Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) ? target : target.getParent());
    }

    private void openFolder(Path folder) {
        String xdgOpen = host.command("xdg-open").map(Path::toString)
                .orElseThrow(() -> new LaunchFailedException("No file manager answers and xdg-open is not installed"));
        List<String> command = new ArrayList<>();
        host.command("setsid").ifPresent(setsid -> command.add(setsid.toString()));
        command.add(xdgOpen);
        command.add(folder.toString());
        try {
            commands.start(command);
        } catch (IOException | RuntimeException e) {
            log.warn("xdg-open did not start: {}", e.toString());
            throw new LaunchFailedException("The operating system did not start " + xdgOpen);
        }
    }
}
