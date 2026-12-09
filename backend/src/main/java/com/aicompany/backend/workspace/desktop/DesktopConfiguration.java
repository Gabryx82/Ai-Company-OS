package com.aicompany.backend.workspace.desktop;

import com.aicompany.backend.software.service.HostEnvironment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * PHASE 33 (ADR-040): the desktop the file explorer uses. Tests replace it with a
 * {@code @Primary} fake, as they do the Software Hub's host beans.
 */
@Configuration(proxyBeanMethods = false)
public class DesktopConfiguration {

    @Bean
    DesktopShell desktopShell(HostEnvironment host, @Value("${aicos.launcher.enabled:true}") boolean launcherEnabled) {
        // PHASE 38 (ADR-048): the freedesktop Trash and file manager on Linux.
        if (host.linux()) {
            return new LinuxDesktopShell(launcherEnabled, host);
        }
        return new WindowsDesktopShell(host.windows(), launcherEnabled, host.variables());
    }
}
