package com.aicompany.backend.software.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PHASE 38 (ADR-048): where desktop apps keep a user's settings. On Windows
 * {@code %APPDATA%}; on Linux {@code $XDG_CONFIG_HOME}, by default {@code ~/.config} --
 * where Claude Desktop, Antigravity and every Electron app write theirs. Before, Linux got
 * {@code ~/AppData/Roaming}, a folder no Linux program writes.
 */
class UserDataFoldersTest {

    private static final Path HOME = Path.of("/home/op");

    @Test
    void onWindowsSettingsAreInAppData() {
        assertThat(UserDataFolders.config(HostPlatform.WINDOWS, Map.of("APPDATA", "C:\\Users\\op\\AppData\\Roaming"), HOME))
                .isEqualTo(Path.of("C:\\Users\\op\\AppData\\Roaming"));
        assertThat(UserDataFolders.config(HostPlatform.WINDOWS, Map.of(), HOME))
                .isEqualTo(HOME.resolve("AppData").resolve("Roaming"));
        assertThat(UserDataFolders.localData(HostPlatform.WINDOWS, Map.of("LOCALAPPDATA", "C:\\L"), HOME))
                .isEqualTo(Path.of("C:\\L"));
    }

    @Test
    void onLinuxSettingsAreInTheXdgConfigFolder() {
        assertThat(UserDataFolders.config(HostPlatform.LINUX, Map.of(), HOME)).isEqualTo(Path.of("/home/op/.config"));
        assertThat(UserDataFolders.config(HostPlatform.LINUX, Map.of("XDG_CONFIG_HOME", "/data/cfg"), HOME))
                .isEqualTo(Path.of("/data/cfg"));
        // The specification: a relative value is invalid and ignored.
        assertThat(UserDataFolders.config(HostPlatform.LINUX, Map.of("XDG_CONFIG_HOME", "cfg"), HOME))
                .isEqualTo(Path.of("/home/op/.config"));
        // APPDATA means nothing on Linux, even if something set it.
        assertThat(UserDataFolders.config(HostPlatform.LINUX, Map.of("APPDATA", "/x"), HOME))
                .isEqualTo(Path.of("/home/op/.config"));
    }

    @Test
    void onLinuxLocalDataIsInTheXdgDataFolder() {
        assertThat(UserDataFolders.localData(HostPlatform.LINUX, Map.of(), HOME)).isEqualTo(Path.of("/home/op/.local/share"));
        assertThat(UserDataFolders.localData(HostPlatform.LINUX, Map.of("XDG_DATA_HOME", "/d"), HOME)).isEqualTo(Path.of("/d"));
    }
}
