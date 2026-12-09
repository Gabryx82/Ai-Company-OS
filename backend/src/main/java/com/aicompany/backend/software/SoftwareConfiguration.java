package com.aicompany.backend.software;

import com.aicompany.backend.software.detect.HostSoftwareDetector;
import com.aicompany.backend.software.detect.HostSoftwareIcons;
import com.aicompany.backend.software.detect.SoftwareDetector;
import com.aicompany.backend.software.detect.SoftwareIcons;
import com.aicompany.backend.software.launch.ProcessSoftwareLauncher;
import com.aicompany.backend.software.launch.SoftwareLauncher;
import com.aicompany.backend.software.service.HostEnvironment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * The host-facing beans of the Software Hub. Tests replace all of them with
 * {@code @Primary} fakes: no test runs PowerShell or starts a process.
 *
 * <p>PHASE 38 (ADR-048): detection and launch work on Windows and on Linux, each with
 * its own tools; the host's platform decides which.
 *
 * <p>{@code aicos.launcher.enabled} (default {@code true}) switches the real
 * launcher off without touching detection -- ADR-019 I6.
 */
@Configuration(proxyBeanMethods = false)
public class SoftwareConfiguration {

    @Bean
    HostEnvironment hostEnvironment() {
        return HostEnvironment.current();
    }

    @Bean
    SoftwareDetector softwareDetector(HostEnvironment host) {
        return new HostSoftwareDetector(host.variables(), host.platform(), Clock.systemUTC());
    }

    @Bean
    SoftwareIcons softwareIcons(HostEnvironment host) {
        return new HostSoftwareIcons(host.variables(), host.windows());
    }

    @Bean
    SoftwareLauncher softwareLauncher(HostEnvironment host,
                                      @Value("${aicos.launcher.enabled:true}") boolean enabled) {
        return new ProcessSoftwareLauncher(enabled, host.platform(), host);
    }
}
