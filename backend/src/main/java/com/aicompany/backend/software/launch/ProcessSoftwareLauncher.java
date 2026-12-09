package com.aicompany.backend.software.launch;

import com.aicompany.backend.software.exception.LaunchFailedException;
import com.aicompany.backend.software.exception.LauncherUnavailableException;
import com.aicompany.backend.software.service.HostEnvironment;
import com.aicompany.backend.software.service.HostPlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The real launcher. A {@link ProcessBuilder} with separate arguments -- no
 * shell, so nothing in an argument is ever parsed as a command (ADR-019 I3) --
 * and its output discarded, so a chatty program cannot fill a pipe nobody reads.
 *
 * <p>PHASE 38 (ADR-048): it starts programs on Linux too. There a program is started
 * through {@code setsid}, in a session of its own: it belongs to the operator from then
 * on and outlives the control plane, as a program Windows starts does -- not a child
 * that a stop of the control plane's process group would take down with it.
 */
public class ProcessSoftwareLauncher implements SoftwareLauncher {

    private static final Logger log = LoggerFactory.getLogger(ProcessSoftwareLauncher.class);

    private final Optional<String> unavailable;
    private final HostPlatform platform;
    private final HostEnvironment host;

    /** PHASE 36: off by configuration and off because the host has no desktop support are two different reasons. */
    public ProcessSoftwareLauncher(boolean enabled, HostPlatform platform, HostEnvironment host) {
        this.platform = platform;
        this.host = host;
        this.unavailable = !enabled
                ? Optional.of("The launcher is switched off on this control plane (aicos.launcher.enabled=false)")
                : !platform.desktop()
                ? Optional.of("Launching local software is supported only when the control plane runs on Windows or Linux")
                : Optional.empty();
    }

    public ProcessSoftwareLauncher(boolean enabled, HostPlatform platform) {
        this(enabled, platform, null);
    }

    /** Before PHASE 38: Windows or nothing. */
    public ProcessSoftwareLauncher(boolean enabled, boolean windows) {
        this(enabled, windows ? HostPlatform.WINDOWS : HostPlatform.OTHER);
    }

    @Override
    public Optional<String> unavailable() {
        return unavailable;
    }

    /** The command line the system is given: the plan's, on Linux behind {@code setsid} when there is one. */
    public List<String> processCommand(LaunchPlan plan) {
        if (platform != HostPlatform.LINUX || host == null) {
            return plan.command();
        }
        Optional<Path> setsid = host.command("setsid");
        if (setsid.isEmpty()) {
            return plan.command();
        }
        List<String> command = new ArrayList<>();
        command.add(setsid.get().toString());
        command.addAll(plan.command());
        return List.copyOf(command);
    }

    @Override
    public void start(LaunchPlan plan) {
        if (unavailable.isPresent()) {
            throw new LauncherUnavailableException(unavailable.get());
        }
        try {
            ProcessBuilder builder = new ProcessBuilder(processCommand(plan))
                    .directory(plan.workingDirectory().toFile())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            if (platform == HostPlatform.LINUX) {
                // Nothing will ever write to it: a program that reads its input sees the end at once.
                builder.redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
            }
            builder.start();
            log.info("Launched {}", plan.command().getFirst());
        } catch (IOException | RuntimeException e) {
            log.warn("Launch of {} failed: {}", plan.command().getFirst(), e.toString());
            throw new LaunchFailedException("The operating system did not start " + plan.command().getFirst());
        }
    }
}
