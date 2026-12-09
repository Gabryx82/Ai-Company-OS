package com.aicompany.backend.software.service;

import com.aicompany.backend.software.detect.PathTemplate;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The machine the control plane runs on -- environment variables, operating
 * system, and the terminal command-line tools open in -- as one injectable value,
 * so that tests describe a machine instead of reading the real one.
 *
 * <p>PHASE 38 (ADR-048): the operating system is a {@link HostPlatform}, not a
 * yes-or-no on Windows, and the terminal is Windows Terminal on Windows and a
 * terminal emulator on Linux ({@link #findLinuxTerminal}).
 *
 * @param terminalProgram {@code wt.exe}, a Linux terminal emulator, or {@code null} when there is none.
 */
public record HostEnvironment(Map<String, String> variables, HostPlatform platform, Path terminalProgram, Path home) {

    /** Before PHASE 38 a machine was Windows or nothing: kept for the callers that describe one. */
    public HostEnvironment(Map<String, String> variables, boolean windows, Path windowsTerminal, Path home) {
        this(variables, windows ? HostPlatform.WINDOWS : HostPlatform.OTHER, windowsTerminal, home);
    }

    public static HostEnvironment current() {
        Map<String, String> variables = System.getenv();
        HostPlatform platform = HostPlatform.current();
        Path terminal = switch (platform) {
            case WINDOWS -> findWindowsTerminal(variables).orElse(null);
            case LINUX -> findLinuxTerminal(variables).orElse(null);
            case OTHER -> null;
        };
        return new HostEnvironment(variables, platform, terminal, Path.of(System.getProperty("user.home")));
    }

    public boolean windows() {
        return platform == HostPlatform.WINDOWS;
    }

    public boolean linux() {
        return platform == HostPlatform.LINUX;
    }

    /**
     * The Store install puts {@code wt.exe} in {@code WindowsApps} as an app-execution
     * alias: a reparse point Java cannot follow, so {@code Files.exists(path)} answers
     * false for a terminal that is there -- found by the operator on 2026-09-25, every
     * command-line tool refused with "wt.exe is not installed". The alias is checked
     * without following it; an install elsewhere is found on the PATH.
     */
    static Optional<Path> findWindowsTerminal(Map<String, String> variables) {
        Stream<Path> alias = PathTemplate.expand("%LOCALAPPDATA%\\Microsoft\\WindowsApps\\wt.exe", variables)
                .map(Path::of).stream();
        Stream<Path> onPath = pathDirectories(variables).stream().flatMap(dir -> {
            try {
                return Stream.of(Path.of(dir, "wt.exe"));
            } catch (InvalidPathException malformed) {
                return Stream.empty();
            }
        });
        return Stream.concat(alias, onPath)
                .filter(candidate -> Files.exists(candidate, LinkOption.NOFOLLOW_LINKS))
                .findFirst();
    }

    /**
     * The Linux terminal emulators a command-line tool can open in, in the order they are
     * looked for, each with the arguments that set its working folder and introduce the
     * command. {@code xdg-terminal-exec} first: it is the freedesktop way to reach the
     * operator's own choice (Omarchy sets it as {@code $TERMINAL}).
     */
    static final Map<String, TerminalStyle> LINUX_TERMINALS = linuxTerminals();

    /** How a terminal emulator is told the folder and the command: {@code {dir}} is replaced by the folder. */
    record TerminalStyle(String displayName, List<String> beforeCommand) {
    }

    private static Map<String, TerminalStyle> linuxTerminals() {
        java.util.LinkedHashMap<String, TerminalStyle> out = new java.util.LinkedHashMap<>();
        out.put("xdg-terminal-exec", new TerminalStyle("Terminale predefinito", List.of("--dir={dir}")));
        out.put("kitty", new TerminalStyle("Kitty", List.of("--directory", "{dir}")));
        out.put("foot", new TerminalStyle("Foot", List.of("--working-directory={dir}")));
        out.put("alacritty", new TerminalStyle("Alacritty", List.of("--working-directory", "{dir}", "-e")));
        out.put("ghostty", new TerminalStyle("Ghostty", List.of("--working-directory={dir}", "-e")));
        out.put("wezterm", new TerminalStyle("WezTerm", List.of("start", "--cwd", "{dir}", "--")));
        out.put("konsole", new TerminalStyle("Konsole", List.of("--workdir", "{dir}", "-e")));
        out.put("gnome-terminal", new TerminalStyle("GNOME Terminal", List.of("--working-directory={dir}", "--")));
        out.put("xfce4-terminal", new TerminalStyle("Xfce Terminal", List.of("--working-directory={dir}", "-x")));
        out.put("xterm", new TerminalStyle("XTerm", List.of("-e")));
        return java.util.Collections.unmodifiableMap(out);
    }

    /**
     * {@code $TERMINAL} when it names an emulator this table knows, then the first of the
     * table on the PATH. An emulator nobody wrote down is not guessed at: its flags are
     * unknown, and a wrong one would run nothing or something else.
     */
    static Optional<Path> findLinuxTerminal(Map<String, String> variables) {
        List<String> names = new ArrayList<>();
        String chosen = lookup(variables, "TERMINAL");
        if (chosen != null && !chosen.isBlank()) {
            String name = Path.of(chosen.strip()).getFileName().toString();
            if (LINUX_TERMINALS.containsKey(name)) {
                if (chosen.strip().startsWith("/")) {
                    Path absolute = Path.of(chosen.strip());
                    if (Files.isRegularFile(absolute) && Files.isExecutable(absolute)) {
                        return Optional.of(absolute);
                    }
                }
                names.add(name);
            }
        }
        names.addAll(LINUX_TERMINALS.keySet());
        for (String name : names) {
            Optional<Path> found = findOnPath(name, variables, HostPlatform.LINUX);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    public Optional<Path> terminal() {
        return Optional.ofNullable(terminalProgram);
    }

    /** PHASE 38 (ADR-048): the terminal as the console names it -- "Windows Terminal", "Alacritty", … */
    public Optional<String> terminalName() {
        if (terminalProgram == null) {
            return Optional.empty();
        }
        if (windows()) {
            return Optional.of("Windows Terminal");
        }
        return Optional.ofNullable(LINUX_TERMINALS.get(terminalProgram.getFileName().toString()))
                .map(TerminalStyle::displayName);
    }

    /**
     * The terminal's command line before the tool's own: on Windows {@code wt.exe -d <folder>},
     * on Linux the emulator with its own way of saying the folder and the command.
     */
    public Optional<List<String>> terminalCommand(Path folder) {
        if (terminalProgram == null) {
            return Optional.empty();
        }
        List<String> command = new ArrayList<>();
        command.add(terminalProgram.toString());
        if (windows()) {
            command.addAll(List.of("-d", folder.toString()));
            return Optional.of(command);
        }
        TerminalStyle style = LINUX_TERMINALS.get(terminalProgram.getFileName().toString());
        if (style == null) {
            return Optional.empty();
        }
        style.beforeCommand().forEach(argument -> command.add(argument.replace("{dir}", folder.toString())));
        return Optional.of(command);
    }

    /** A program on this machine's PATH: on Windows with the {@code PATHEXT} extensions, on Linux as named. */
    public Optional<Path> command(String name) {
        return findOnPath(name, variables, platform);
    }

    public static Optional<Path> findOnPath(String name, Map<String, String> variables, HostPlatform platform) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")) {
            return Optional.empty();
        }
        List<String> extensions = platform == HostPlatform.WINDOWS
                ? List.of(Optional.ofNullable(lookup(variables, "PATHEXT")).orElse(".COM;.EXE;.BAT;.CMD").split(";"))
                : List.of("");
        for (String directory : pathDirectories(variables)) {
            for (String extension : extensions) {
                try {
                    Path candidate = Path.of(directory, name + extension.toLowerCase(Locale.ROOT));
                    if (Files.isRegularFile(candidate)
                            && (platform == HostPlatform.WINDOWS || Files.isExecutable(candidate))) {
                        return Optional.of(candidate);
                    }
                } catch (InvalidPathException malformed) {
                    // an entry of the PATH that is not a path contributes nothing
                }
            }
        }
        return Optional.empty();
    }

    private static List<String> pathDirectories(Map<String, String> variables) {
        String path = Optional.ofNullable(lookup(variables, "PATH")).orElse("");
        return Stream.of(path.split(File.pathSeparator)).map(String::strip).filter(dir -> !dir.isEmpty()).toList();
    }

    /** Windows names are case-insensitive, Linux names are not: the exact name first. */
    static String lookup(Map<String, String> variables, String name) {
        String exact = variables.get(name);
        if (exact != null) {
            return exact;
        }
        return variables.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }
}
