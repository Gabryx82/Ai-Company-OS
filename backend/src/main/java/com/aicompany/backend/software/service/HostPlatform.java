package com.aicompany.backend.software.service;

import java.util.Locale;

/**
 * PHASE 38 (ADR-048): the operating system the control plane runs on, as far as
 * the host-facing parts care. Windows and Linux each have their own way to find,
 * open and remove things on the desktop; anything else gets neither, and says so.
 */
public enum HostPlatform {
    WINDOWS,
    LINUX,
    OTHER;

    /** From {@code os.name}: "Windows 11", "Linux", "Mac OS X"… */
    public static HostPlatform of(String osName) {
        String name = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (name.startsWith("windows")) {
            return WINDOWS;
        }
        if (name.startsWith("linux")) {
            return LINUX;
        }
        return OTHER;
    }

    public static HostPlatform current() {
        return of(System.getProperty("os.name", ""));
    }

    /** The operator's local settings file, as a message tells them where to write: Windows' way unless on Linux. */
    public String localEnvFile() {
        return this == LINUX ? "~/.aicos/local.env" : "%USERPROFILE%\\.aicos\\local.env";
    }

    /** Whether programs can be found and opened here: Windows, and since PHASE 38 Linux. */
    public boolean desktop() {
        return this != OTHER;
    }
}
