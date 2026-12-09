package com.aicompany.backend.software.controller;

import com.aicompany.backend.software.service.HostEnvironment;
import com.aicompany.backend.software.service.HostPlatform;
import com.aicompany.backend.workspace.desktop.DesktopShell;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PHASE 38 (ADR-048): the machine the control plane runs on, as the console names it -- so a
 * Linux host says "Cestino" and its own terminal instead of Windows' names.
 */
@RestController
public class HostController {

    /**
     * @param platform    WINDOWS, LINUX or OTHER
     * @param terminal    the external terminal a CLI opens in, or {@code null} when there is none
     * @param trash       where a deleted file goes
     * @param fileManager what shows a file in its folder
     */
    public record HostResponse(HostPlatform platform, @Nullable String terminal, String trash, String fileManager) {
    }

    private final HostEnvironment host;
    private final DesktopShell desktop;

    public HostController(HostEnvironment host, DesktopShell desktop) {
        this.host = host;
        this.desktop = desktop;
    }

    @GetMapping("/api/host")
    public HostResponse host() {
        return new HostResponse(host.platform(), host.terminalName().orElse(null), desktop.trashName(),
                desktop.fileManagerName());
    }
}
