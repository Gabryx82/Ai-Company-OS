import { useEffect, useState } from "react";
import type { HostInfo } from "./api/types";
import { useApi } from "./context";

/**
 * PHASE 38 (ADR-048): the names of the machine's terminal, trash and file manager.
 * Until the control plane answers -- or when it cannot -- they are Windows' ones,
 * the console's first home, so nothing changes there.
 */
export const WINDOWS_HOST: HostInfo = {
  platform: "WINDOWS", terminal: "Windows Terminal", trash: "Cestino di Windows", fileManager: "Esplora risorse",
};

export function useHost(): HostInfo {
  const api = useApi();
  const [host, setHost] = useState<HostInfo>(WINDOWS_HOST);
  useEffect(() => {
    let live = true;
    api.host().then((found) => { if (live) setHost(found); }).catch(() => { /* Windows' names stay */ });
    return () => { live = false; };
  }, [api]);
  return host;
}

/** "in Esplora risorse" on Windows, "nel file manager" on Linux. */
export function inFileManager(host: HostInfo): string {
  return host.platform === "LINUX" ? `nel ${host.fileManager}` : `in ${host.fileManager}`;
}

/** "da Esplora risorse" on Windows, "dal file manager" on Linux. */
export function fromFileManager(host: HostInfo): string {
  return host.platform === "LINUX" ? `dal ${host.fileManager}` : `da ${host.fileManager}`;
}

/** Where a command-line tool opens outside the page: Windows Terminal, or the Linux host's own terminal. */
export function terminalName(host: HostInfo): string {
  return host.platform === "LINUX" ? host.terminal ?? "un terminale esterno" : "Windows Terminal";
}
