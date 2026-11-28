package com.aicompany.backend.harness.hub;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 2026-11-28, copying taste-skill (1631 files) into an application: Windows refuses to
 * rename a folder while another program -- the antivirus reading the files just written --
 * holds one of them open, and lets go within moments (measured: one rename in five
 * refused once, accepted 50 ms later). The Hub gave up at the first refusal.
 */
class HubFilesTest {

    @TempDir
    Path tmp;

    @Test
    void aFolderAnotherProgramHoldsForAMomentIsMovedOnceItLetsGo() throws Exception {
        Path from = tmp.resolve("stage");
        Path held = from.resolve("assets/icon.svg");
        Files.createDirectories(held.getParent());
        Files.writeString(held, "<svg/>", StandardCharsets.UTF_8);
        Path to = tmp.resolve("skills/taste");
        Files.createDirectories(to.getParent());

        // java.io opens without FILE_SHARE_DELETE: on Windows the folder cannot be renamed while this is open.
        FileInputStream other = new FileInputStream(held.toFile());
        CompletableFuture<Void> letGo = CompletableFuture.runAsync(() -> close(other),
                CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));
        try {
            HubFiles.move(from, to);
        } finally {
            letGo.join();
        }

        assertThat(to.resolve("assets/icon.svg")).hasContent("<svg/>");
        assertThat(from).doesNotExist();
    }

    private static void close(FileInputStream stream) {
        try {
            stream.close();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
