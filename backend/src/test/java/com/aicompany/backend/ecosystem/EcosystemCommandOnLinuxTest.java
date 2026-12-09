package com.aicompany.backend.ecosystem;

import com.aicompany.backend.software.model.LaunchKind;
import com.aicompany.backend.software.model.Software;
import com.aicompany.backend.software.model.SoftwareCategory;
import com.aicompany.backend.software.model.SoftwareDefinition;
import com.aicompany.backend.software.service.HostPlatform;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** PHASE 38 (ADR-048): the start panel shows the command that this host would run. */
class EcosystemCommandOnLinuxTest {

    @Test
    void onLinuxTheLinuxCommandIsShownAndOnWindowsTheWindowsOne() {
        Software ollama = service("C:\\Ollama\\ollama.exe", List.of("serve"), "ollama", List.of("serve"), null);

        assertThat(EcosystemService.commandOf(ollama, HostPlatform.LINUX)).isEqualTo("ollama serve");
        assertThat(EcosystemService.commandOf(ollama, HostPlatform.WINDOWS)).isEqualTo("C:\\Ollama\\ollama.exe serve");
    }

    @Test
    void anEntryKnownOnLinuxOnlyByItsApplicationEntryIsOpenedThroughIt() {
        Software app = service(null, List.of(), null, List.of(), "org.example.Service");

        assertThat(EcosystemService.commandOf(app, HostPlatform.LINUX)).isEqualTo("gtk-launch org.example.Service");
        assertThat(EcosystemService.commandOf(app, HostPlatform.WINDOWS)).isNull();
    }

    @Test
    void withoutLinuxFieldsTheSharedCommandIsShown() {
        Software webui = service("docker", List.of("start", "open-webui"), null, List.of(), null);

        assertThat(EcosystemService.commandOf(webui, HostPlatform.LINUX)).isEqualTo("docker start open-webui");
    }

    private static Software service(String exe, List<String> args, String linuxExe, List<String> linuxArgs,
                                    String desktopId) {
        return new Software("svc", new SoftwareDefinition("Svc", SoftwareCategory.IDE, "role", null, List.of(),
                List.of(), LaunchKind.LOCAL_SERVICE, null, exe, args, false, null, "http://127.0.0.1:9", null, false,
                null, false, null, null, null, null, true, null, List.of(), linuxExe, linuxArgs, desktopId));
    }
}
