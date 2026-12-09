package com.aicompany.backend.ecosystem;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Whether a program is already running, by its executable (ADR-028 §1): the
 * second half of "never start twice" -- an app can be open while its service
 * does not answer yet (Open WebUI's desktop app, found in the PHASE 27 smoke).
 * Generic launchers (PowerShell, cmd, a shell, …) say nothing about what they launch and
 * are never taken as evidence.
 */
@Component
public class ProcessProbe {

    static final Set<String> GENERIC = Set.of("powershell.exe", "pwsh.exe", "cmd.exe", "wscript.exe", "cscript.exe",
            "explorer.exe", "python.exe", "pythonw.exe", "node.exe", "java.exe", "javaw.exe",
            // a docker CLI process says nothing about whether a given container is up
            "docker.exe",
            // PHASE 38 (ADR-048): the same launchers on Linux, which carry no extension
            "sh", "bash", "dash", "zsh", "fish", "env", "setsid", "nohup", "xdg-open", "gio", "gtk-launch",
            "python", "python3", "node", "java", "docker", "flatpak", "snap");

    public boolean isRunning(Path executable) {
        if (executable == null || GENERIC.contains(executable.getFileName().toString().toLowerCase(Locale.ROOT))) {
            return false;
        }
        String wanted = executable.toAbsolutePath().normalize().toString();
        // On Linux a process reports the file it runs, after links: a command found through one is that file.
        String real = realPath(executable);
        if (real != null && GENERIC.contains(Path.of(real).getFileName().toString().toLowerCase(Locale.ROOT))) {
            return false;
        }
        return ProcessHandle.allProcesses().anyMatch(p -> p.info().command()
                .map(c -> c.equalsIgnoreCase(wanted) || c.equalsIgnoreCase(real)).orElse(false));
    }

    private static String realPath(Path executable) {
        try {
            return Files.exists(executable) ? executable.toRealPath().toString() : null;
        } catch (IOException | SecurityException e) {
            return null;
        }
    }
}
