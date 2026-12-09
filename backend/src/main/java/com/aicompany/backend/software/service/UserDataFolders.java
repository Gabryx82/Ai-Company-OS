package com.aicompany.backend.software.service;

import java.nio.file.Path;
import java.util.Map;

/**
 * PHASE 38 (ADR-048): where desktop apps keep a user's data, by system.
 *
 * <ul>
 *   <li>settings ("roaming"): {@code %APPDATA%} on Windows; on Linux
 *       {@code $XDG_CONFIG_HOME}, by default {@code ~/.config} -- where Claude Desktop,
 *       Antigravity and every Electron app write theirs;</li>
 *   <li>local data: {@code %LOCALAPPDATA%} on Windows; on Linux {@code $XDG_DATA_HOME},
 *       by default {@code ~/.local/share}.</li>
 * </ul>
 * A relative XDG value is ignored, as the Base Directory specification says. Elsewhere
 * the Windows defaults stay, as before PHASE 38.
 */
public final class UserDataFolders {

    private UserDataFolders() {
    }

    public static Path config(HostPlatform platform, Map<String, String> environment, Path home) {
        if (platform == HostPlatform.LINUX) {
            return xdg(environment, "XDG_CONFIG_HOME").orElse(home.resolve(".config"));
        }
        return windows(environment, "APPDATA").orElse(home.resolve("AppData").resolve("Roaming"));
    }

    public static Path localData(HostPlatform platform, Map<String, String> environment, Path home) {
        if (platform == HostPlatform.LINUX) {
            return xdg(environment, "XDG_DATA_HOME").orElse(home.resolve(".local").resolve("share"));
        }
        return windows(environment, "LOCALAPPDATA").orElse(home.resolve("AppData").resolve("Local"));
    }

    /** The folders of the machine the control plane runs on. */
    public static Path config(Path home) {
        return config(HostPlatform.current(), System.getenv(), home);
    }

    public static Path localData(Path home) {
        return localData(HostPlatform.current(), System.getenv(), home);
    }

    private static java.util.Optional<Path> xdg(Map<String, String> environment, String name) {
        String value = environment.get(name);
        return value != null && value.strip().startsWith("/") ? java.util.Optional.of(Path.of(value.strip()))
                : java.util.Optional.empty();
    }

    private static java.util.Optional<Path> windows(Map<String, String> environment, String name) {
        String value = HostEnvironment.lookup(environment, name);
        return value == null || value.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(Path.of(value.strip()));
    }
}
