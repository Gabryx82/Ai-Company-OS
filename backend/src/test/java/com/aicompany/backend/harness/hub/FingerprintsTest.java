package com.aicompany.backend.harness.hub;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A folder the Hub copies -- into the library, or from it into an application -- is read
 * whole or refused (2026-11-28, taste-skill 2.5.1): never cut short at a limit, as it was
 * at 500 files and 6 levels.
 */
class FingerprintsTest {

    @TempDir
    Path folder;

    @Test
    void aFolderWithMoreFilesThanAPackageMayHaveIsRefusedNotCut() throws IOException {
        write("SKILL.md");
        write("a.txt");
        write("b.txt");

        assertThat(Fingerprints.whole(folder, 3)).hasSize(3);
        write("c.txt");
        assertThatThrownBy(() -> Fingerprints.whole(folder, 3))
                .isInstanceOf(HubProblemException.class)
                .hasMessageContaining("più di 3 file");
    }

    @Test
    void aFolderWithFilesDeeperThanTheHubReadsIsRefusedNotCut() throws IOException {
        write("SKILL.md");
        write("1/2/3/4/5/six.txt");
        assertThat(Fingerprints.whole(folder, 10)).hasSize(2);

        write("1/2/3/4/5/6/seven.txt");
        assertThatThrownBy(() -> Fingerprints.whole(folder, 10))
                .isInstanceOf(HubProblemException.class)
                .hasMessageContaining(Fingerprints.MAX_DEPTH + " livelli");
    }

    @Test
    void whatIsNotPartOfASkillIsLeftOutBeforeCountingAndMeasuringDepth() throws IOException {
        write("SKILL.md");
        write(".git/objects/aa/bb/cc/dd/ee/ff/object");
        write("node_modules/a/b/c/d/e/f/g/index.js");
        write(Fingerprints.MARKER);

        assertThat(Fingerprints.whole(folder, 1)).containsExactly(folder.resolve("SKILL.md"));
    }

    @Test
    void aPackageMayHoldASkillAsLargeAsTasteSkill() {
        // taste-skill 2.5.1, measured on the operator's PC on 2026-11-28: 1631 files, 39 MB, 5 levels deep.
        assertThat(PackagePaths.MAX_FILES).isGreaterThanOrEqualTo(1631 * 2);
        assertThat(PackagePaths.MAX_TOTAL).isGreaterThanOrEqualTo(39L * 1024 * 1024);
        assertThat(Fingerprints.MAX_DEPTH).isGreaterThanOrEqualTo(5);
        assertThat(Fingerprints.files(folder)).isEmpty();
    }

    private void write(String relative) throws IOException {
        Path file = folder.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, relative, StandardCharsets.UTF_8);
    }
}
