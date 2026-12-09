package com.aicompany.backend.software.model;

import java.util.List;

/**
 * Everything a catalog entry says, minus its key and bookkeeping. The shape the
 * catalog file, the create request and the update request share, so that there
 * is one list of fields and not three that drift.
 */
public record SoftwareDefinition(
        String name,
        SoftwareCategory category,
        String role,
        String purpose,
        List<String> capabilities,
        List<String> projectTypes,
        LaunchKind launchKind,
        String appId,
        String executable,
        List<String> executableArgs,
        boolean openFolder,
        String cliCommand,
        String url,
        String healthUrl,
        boolean embeddable,
        String embedNote,
        boolean executionTarget,
        String requirements,
        String configuration,
        String iconUrl,
        String incompatibleReason,
        Boolean enabled,
        // PHASE 33 (ADR-040): «Apri con».
        List<String> fileArgs,
        List<String> fileTypes,
        // PHASE 38 (ADR-048): how the entry is found and opened when the control plane runs on Linux.
        String linuxExecutable,
        List<String> linuxExecutableArgs,
        String linuxDesktopId) {

    /** Without the Linux fields: an entry that says nothing about Linux. */
    public SoftwareDefinition(String name, SoftwareCategory category, String role, String purpose,
                              List<String> capabilities, List<String> projectTypes, LaunchKind launchKind,
                              String appId, String executable, List<String> executableArgs, boolean openFolder,
                              String cliCommand, String url, String healthUrl, boolean embeddable, String embedNote,
                              boolean executionTarget, String requirements, String configuration, String iconUrl,
                              String incompatibleReason, Boolean enabled, List<String> fileArgs,
                              List<String> fileTypes) {
        this(name, category, role, purpose, capabilities, projectTypes, launchKind, appId, executable, executableArgs,
                openFolder, cliCommand, url, healthUrl, embeddable, embedNote, executionTarget, requirements,
                configuration, iconUrl, incompatibleReason, enabled, fileArgs, fileTypes, null, List.of(), null);
    }
}
