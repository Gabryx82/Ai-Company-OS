package com.aicompany.backend.usage;

import com.aicompany.backend.software.service.UserDataFolders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PHASE 38 (ADR-048): the Consumi page reads Antigravity's quotas where the app keeps
 * them -- on Linux under {@code ~/.config}, not {@code ~/AppData/Roaming}.
 */
@EnabledOnOs(OS.LINUX)
class UsageFoldersOnLinuxTest {

    @Test
    void antigravitysDataIsInTheXdgConfigFolderUnlessConfigured() {
        Path home = Path.of(System.getProperty("user.home"));

        assertThat(UsageConfiguration.userData("", "Antigravity"))
                .isEqualTo(UserDataFolders.config(home).resolve("Antigravity"));
        assertThat(UsageConfiguration.userData("", "Antigravity IDE").toString()).doesNotContain("AppData");
        assertThat(UsageConfiguration.userData("/srv/ag", "Antigravity")).isEqualTo(Path.of("/srv/ag"));
    }
}
