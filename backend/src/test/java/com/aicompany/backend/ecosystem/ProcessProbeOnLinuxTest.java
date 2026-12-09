package com.aicompany.backend.ecosystem;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * PHASE 38 (ADR-048): "is it already open?" on Linux -- launchers carry no {@code .exe}, and a
 * command found through a link runs as the file the link points to.
 */
class ProcessProbeOnLinuxTest {

    private final ProcessProbe probe = new ProcessProbe();
    private Process sleeper;

    @BeforeEach
    void onLinux() {
        assumeTrue(System.getProperty("os.name", "").toLowerCase().startsWith("linux"));
    }

    @AfterEach
    void stop() throws InterruptedException {
        if (sleeper != null) {
            sleeper.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void aGenericLauncherWithoutExeIsNeverEvidence() {
        Path java = Path.of(ProcessHandle.current().info().command().orElseThrow());

        assertThat(probe.isRunning(java)).as("the JVM running this test is a java process").isFalse();
    }

    @Test
    void aProgramFoundThroughALinkIsSeenRunning(@TempDir Path dir) throws Exception {
        Path sleep = Path.of("/usr/bin/sleep");
        assumeTrue(Files.isExecutable(sleep));
        Path link = Files.createSymbolicLink(dir.resolve("napper"), sleep);
        sleeper = new ProcessBuilder(link.toString(), "30").start();

        assertThat(probe.isRunning(link)).isTrue();
        assertThat(probe.isRunning(dir.resolve("absent"))).isFalse();
    }
}
