import { describe, expect, it } from "vitest";
import { fromFileManager, inFileManager, terminalName, WINDOWS_HOST } from "./host";

const LINUX = { platform: "LINUX" as const, terminal: "Ghostty", trash: "Cestino", fileManager: "file manager" };

describe("the host's names (ADR-048)", () => {
  it("keeps Windows' names on Windows", () => {
    expect(inFileManager(WINDOWS_HOST)).toBe("in Esplora risorse");
    expect(fromFileManager(WINDOWS_HOST)).toBe("da Esplora risorse");
    expect(terminalName(WINDOWS_HOST)).toBe("Windows Terminal");
  });

  it("uses the Linux desktop's own on Linux, and a plain phrase when it has no terminal", () => {
    expect(inFileManager(LINUX)).toBe("nel file manager");
    expect(fromFileManager(LINUX)).toBe("dal file manager");
    expect(terminalName(LINUX)).toBe("Ghostty");
    expect(terminalName({ ...LINUX, terminal: null })).toBe("un terminale esterno");
  });
});
