-- PHASE 38 (ADR-048). The Software Hub on Linux: the same catalog entry says how it is
-- found and opened when the control plane runs on Linux, next to what it says for Windows.
--
-- linux_executable: a command looked up on the PATH ("code", "claude-desktop") or an
--   absolute path, with %NAME% placeholders like the Windows column. NULL: none.
-- linux_executable_args: its arguments, one per line, like executable_args.
-- linux_desktop_id: the freedesktop application entry, the file name without ".desktop"
--   ("com.anthropic.Claude"): Linux's Start-menu AppID, opened with gtk-launch.
--
-- Additive: three nullable columns, and two checks made looser, which every existing row
-- passes. On Windows nothing reads the columns.
ALTER TABLE software ADD COLUMN linux_executable VARCHAR(500);
ALTER TABLE software ADD COLUMN linux_executable_args VARCHAR(1000);
ALTER TABLE software ADD COLUMN linux_desktop_id VARCHAR(300);

-- A desktop entry is found by its AppID or executable -- or, now, by how Linux finds it: a
-- program that exists only on Linux is an entry too. Looser than V12's check.
ALTER TABLE software DROP CONSTRAINT software_launch_target_check;
ALTER TABLE software ADD CONSTRAINT software_launch_target_check CHECK (
    (launch_kind = 'DESKTOP' AND (app_id IS NOT NULL OR executable IS NOT NULL
                                  OR linux_executable IS NOT NULL OR linux_desktop_id IS NOT NULL))
    OR (launch_kind = 'CLI' AND cli_command IS NOT NULL)
    OR (launch_kind = 'WEB' AND url IS NOT NULL)
    OR (launch_kind = 'LOCAL_SERVICE' AND url IS NOT NULL));

-- A file is passed only to an executable the catalog names -- the Windows one or, now, the
-- Linux one. Looser than V41's check: every row V41 accepted is accepted here.
ALTER TABLE software DROP CONSTRAINT software_file_args_check;
ALTER TABLE software ADD CONSTRAINT software_file_args_check CHECK (
    file_args IS NULL
    OR (launch_kind = 'DESKTOP' AND (executable IS NOT NULL OR linux_executable IS NOT NULL)
        AND file_args LIKE '%{file}%'));

-- The catalog file only inserts missing keys (ADR-018 §4): the shipped programs get their
-- Linux names here, on databases created before them. Only where the operator set nothing
-- for Linux yet; the row's version moves, so a tag read before this cannot write them away.
-- The names are the ones the programs' own Linux packages install. Programs that exist only
-- for Windows (Visual Studio, Notepad++) or have no Linux build (ChatGPT, Kimi, Verdent,
-- Devin, the Antigravity IDE) get none: on Linux they are "not installed", which is true.
UPDATE software SET linux_executable = 'antigravity', linux_desktop_id = 'antigravity', updated_at = now(),
    version = version + 1
WHERE key = 'antigravity' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'code', linux_desktop_id = 'code', updated_at = now(), version = version + 1
WHERE key = 'vscode-continue' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'idea', updated_at = now(), version = version + 1
WHERE key = 'intellij-junie' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'pycharm', updated_at = now(), version = version + 1
WHERE key = 'pycharm' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'webstorm', updated_at = now(), version = version + 1
WHERE key = 'webstorm' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'netbeans', linux_desktop_id = 'netbeans', updated_at = now(),
    version = version + 1
WHERE key = 'netbeans' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'warp-terminal', linux_desktop_id = 'dev.warp.Warp', updated_at = now(),
    version = version + 1
WHERE key = 'warp' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

-- The Codex desktop app's Linux package (openai-codex-desktop) installs it as "chatgpt".
UPDATE software SET linux_executable = 'chatgpt', linux_desktop_id = 'chatgpt', updated_at = now(),
    version = version + 1
WHERE key = 'codex' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'claude-desktop', linux_desktop_id = 'com.anthropic.Claude',
    updated_at = now(), version = version + 1
WHERE key = 'claude-desktop' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'ollama', linux_executable_args = 'serve', updated_at = now(),
    version = version + 1
WHERE key = 'ollama' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'mysql-workbench', linux_desktop_id = 'mysql-workbench', updated_at = now(),
    version = version + 1
WHERE key = 'mysql-workbench' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'postman', linux_desktop_id = 'postman', updated_at = now(),
    version = version + 1
WHERE key = 'postman' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'virtualbox', linux_desktop_id = 'virtualbox', updated_at = now(),
    version = version + 1
WHERE key = 'virtualbox' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_desktop_id = 'docker-desktop', updated_at = now(), version = version + 1
WHERE key = 'docker-desktop' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'drawio', linux_desktop_id = 'drawio', updated_at = now(),
    version = version + 1
WHERE key = 'drawio' AND linux_executable IS NULL AND linux_desktop_id IS NULL;

UPDATE software SET linux_executable = 'blender', linux_desktop_id = 'blender', updated_at = now(),
    version = version + 1
WHERE key = 'blender' AND linux_executable IS NULL AND linux_desktop_id IS NULL;
