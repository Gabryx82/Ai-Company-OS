package com.aicompany.backend.software;

import com.aicompany.backend.software.repository.SoftwareRepository;
import com.aicompany.backend.support.AbstractPostgresTest;
import com.aicompany.backend.support.AdminSession;
import com.aicompany.backend.support.FakeDesktop;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PHASE 38 (ADR-048): the console names what this machine has -- its terminal, its trash,
 * its file manager -- instead of assuming Windows.
 */
class HostApiTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FakeDesktop desktop;

    @Autowired
    private SoftwareRepository repository;

    @AfterEach
    void windowsAgain() {
        desktop.reset();
        repository.findByKey("gedit").ifPresent(repository::delete);
    }

    @Test
    void theHostSaysItsPlatformAndTheNamesOfItsTools() throws Exception {
        mockMvc.perform(get("/api/host"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platform").value("WINDOWS"))
                .andExpect(jsonPath("$.terminal").value("Windows Terminal"))
                .andExpect(jsonPath("$.trash").value("Cestino di Windows"))
                .andExpect(jsonPath("$.fileManager").value("Esplora risorse"));
    }

    @Test
    void onLinuxTheDesktopsOwnNamesAreGiven() throws Exception {
        desktop.namedAsOnLinux();

        mockMvc.perform(get("/api/host"))
                .andExpect(jsonPath("$.trash").value("Cestino"))
                .andExpect(jsonPath("$.fileManager").value("file manager"));
    }

    /** A program that exists only on Linux is a desktop entry too: by its command, or by its application entry. */
    @Test
    void aDesktopEntryKnownOnlyOnLinuxCanBeAdded() throws Exception {
        String admin = AdminSession.bearer(mockMvc);

        mockMvc.perform(post("/api/software").header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"gedit","name":"gedit","category":"EDITOR","role":"Editor","launchKind":"DESKTOP",
                                 "linuxExecutable":"gedit","linuxDesktopId":"org.gnome.gedit",
                                 "fileArgs":["{file}"],"fileTypes":[".txt"]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linuxExecutable").value("gedit"))
                .andExpect(jsonPath("$.linuxDesktopId").value("org.gnome.gedit"));

        mockMvc.perform(post("/api/software").header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"nothing","name":"Nothing","category":"EDITOR","role":"Editor","launchKind":"DESKTOP"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.executable").exists());
    }
}
