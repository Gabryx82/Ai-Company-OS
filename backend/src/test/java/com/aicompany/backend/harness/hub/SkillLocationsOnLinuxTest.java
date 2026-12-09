package com.aicompany.backend.harness.hub;

import com.aicompany.backend.software.service.UserDataFolders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * PHASE 38 (ADR-048): on Linux Claude Desktop keeps its data in {@code ~/.config/Claude}
 * ({@code $XDG_CONFIG_HOME}), not in a Windows {@code AppData} folder under the home --
 * where the Knowledge Hub looked before, and found nothing.
 */
@EnabledOnOs(OS.LINUX)
class SkillLocationsOnLinuxTest {

    @SuppressWarnings("unchecked")
    @Test
    void claudeDesktopsDataIsLookedForInTheXdgConfigFolder(@TempDir Path home) {
        SkillLocations locations = new SkillLocations(home.toString(), "", "", mock(ObjectProvider.class));

        assertThat(locations.claudeDesktopCandidates().getFirst())
                .isEqualTo(UserDataFolders.config(home).resolve("Claude"))
                .asString().doesNotContain("AppData");
    }
}
