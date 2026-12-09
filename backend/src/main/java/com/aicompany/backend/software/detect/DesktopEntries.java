package com.aicompany.backend.software.detect;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * PHASE 38 (ADR-048): the freedesktop application entries -- the {@code .desktop} files
 * Linux desktops build their application menu from, Linux's Start menu. Only what the
 * Software Hub needs: whether an entry exists for an id, and its icon.
 *
 * <p>Where they are, in the order of the Desktop Entry and Base Directory specifications:
 * {@code $XDG_DATA_HOME/applications} (default {@code ~/.local/share/applications}), then
 * each {@code $XDG_DATA_DIRS/applications} (default {@code /usr/local/share:/usr/share}).
 * The first file with the id wins, so a user's entry with {@code Hidden=true} removes the
 * system's; {@code TryExec} names a program that must exist for the entry to count.
 */
public final class DesktopEntries {

    /** A desktop file id: letters, digits and {@code _.-} -- never a path. */
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_][A-Za-z0-9_.-]*$");

    private static final int MAX_BYTES = 256 * 1024;

    private DesktopEntries() {
    }

    /** One application entry, as far as it was read. */
    public record Entry(Path file, boolean hidden, String tryExec, String icon) {

        /** Whether the menu shows it as an application: not hidden, and its {@code TryExec} program present. */
        public boolean application(Predicate<String> commandExists) {
            if (hidden) {
                return false;
            }
            if (tryExec == null || tryExec.isBlank()) {
                return true;
            }
            String program = tryExec.strip();
            if (program.startsWith("/")) {
                try {
                    Path path = Path.of(program);
                    return Files.isRegularFile(path) && Files.isExecutable(path);
                } catch (InvalidPathException e) {
                    return false;
                }
            }
            return commandExists.test(program);
        }
    }

    /** The folders application entries are read from, most important first. */
    static List<Path> applicationFolders(Map<String, String> environment) {
        List<Path> out = new ArrayList<>();
        String home = environment.getOrDefault("HOME", System.getProperty("user.home"));
        String dataHome = environment.get("XDG_DATA_HOME");
        try {
            out.add((dataHome == null || dataHome.isBlank() ? Path.of(home, ".local", "share") : Path.of(dataHome.strip()))
                    .resolve("applications"));
        } catch (InvalidPathException e) {
            // no personal folder, then
        }
        String dataDirs = environment.get("XDG_DATA_DIRS");
        String dirs = dataDirs == null || dataDirs.isBlank() ? "/usr/local/share:/usr/share" : dataDirs;
        for (String dir : dirs.split(":")) {
            if (dir.isBlank()) {
                continue;
            }
            try {
                out.add(Path.of(dir.strip(), "applications"));
            } catch (InvalidPathException e) {
                // an entry that is not a path contributes nothing
            }
        }
        return out;
    }

    /** The entry that wins for {@code id} (without {@code .desktop}), or empty when no folder has one. */
    public static Optional<Entry> find(String id, Map<String, String> environment) {
        if (id == null || !ID.matcher(id).matches()) {
            return Optional.empty();
        }
        for (Path folder : applicationFolders(environment)) {
            Path file = folder.resolve(id + ".desktop");
            if (Files.isRegularFile(file)) {
                return Optional.of(read(file));
            }
        }
        return Optional.empty();
    }

    /** The keys of the {@code [Desktop Entry]} group that matter here; an unreadable file is a hidden one. */
    static Entry read(Path file) {
        boolean hidden = false;
        String tryExec = null;
        String icon = null;
        try {
            if (Files.size(file) > MAX_BYTES) {
                return new Entry(file, true, null, null);
            }
            boolean inEntry = false;
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.strip();
                if (line.startsWith("[")) {
                    inEntry = line.equals("[Desktop Entry]");
                    continue;
                }
                if (!inEntry || line.startsWith("#")) {
                    continue;
                }
                int equals = line.indexOf('=');
                if (equals <= 0) {
                    continue;
                }
                String key = line.substring(0, equals).strip();
                String value = line.substring(equals + 1).strip();
                switch (key) {
                    case "Hidden" -> hidden = value.equalsIgnoreCase("true");
                    case "TryExec" -> tryExec = value;
                    case "Icon" -> icon = value;
                    default -> {
                        // not needed here
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return new Entry(file, true, null, null);
        }
        return new Entry(file, hidden, tryExec, icon);
    }
}
