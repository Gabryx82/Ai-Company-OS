# ADR-048 — Il control plane su Linux: le funzioni del desktop accanto a quelle di Windows

- **Stato**: Implementata, in attesa della review umana; committata sul branch `autonomous/phase-38-linux-host`, non
  mergiata né pushata
- **Data**: 2026-12-09
- **Decisa da**: agente, su direttiva dell'operatore del 2026-12-09 (sessione avviata da un'altra sessione: «Fai
  funzionare su Linux (Omarchy/Hyprland) le funzioni di AI-Company-OS oggi solo per Windows, senza romperle su
  Windows»; vincolo: «quello che si fa su Omarchy non deve avere ripercussioni su Windows»; poi «Rendi tutto operativo
  per linux come su windows»)
- **Estende**: ADR-019 (avvio dei programmi), ADR-028 (l'ecosistema all'avvio), ADR-029 (il terminale integrato),
  ADR-036 (il Knowledge Hub), ADR-038 (i consumi), ADR-039/ADR-040 (l'esplora file e «Apri con»), ADR-046 §3 (il
  rilevamento). Non ne rivede nessuna su Windows.

## 1. Che cosa non funzionava su Linux

Verificato il 2026-12-09 con il sistema avviato da `aicos` su Omarchy (Hyprland), console su `localhost:5173`:

| Funzione | Su Linux, prima | Perché |
|---|---|---|
| Software Hub, rilevamento | ogni programma desktop **`UNKNOWN`** («non verificabile») | il rilevamento leggeva solo il menu Start (PowerShell) e percorsi `%ProgramFiles%`; fuori da Windows rinunciava |
| Software Hub, avvio | rifiutato: «solo quando il control plane gira su Windows» | `ProcessSoftwareLauncher` accettava solo Windows; le CLI si aprivano solo in `wt.exe` |
| Terminale integrato | l'unica shell, **PowerShell**, «non disponibile» | `TerminalTickets` conosceva solo `powershell.exe` |
| Esplora file, «Sposta nel Cestino» e «Mostra in Esplora risorse» | rifiutati | `WindowsDesktopShell` (Shell.Application via PowerShell) è l'unica implementazione |
| Ecosistema all'avvio | Ollama già attivo; Open WebUI e LiteLLM fermi; **3D Omniverse `UNKNOWN`** | i comandi di avvio sono di Windows (`ollama.exe`, `powershell.exe … start.ps1`) |
| Consumi (Antigravity) e Knowledge Hub (Claude Desktop, Codex) | cartelle sotto `~/AppData/Roaming` e `~/AppData/Local`, che su Linux non esistono | i default erano `%APPDATA%`/`%LOCALAPPDATA%` |

## 2. Decisione

**Una sola piattaforma, due implementazioni scelte dal sistema operativo del control plane.** `HostPlatform`
(`WINDOWS`, `LINUX`, `OTHER`, da `os.name`) decide quale; su Windows il percorso del codice è lo stesso di prima, riga
per riga, e i test che lo coprono non sono cambiati. Su Linux si seguono le specifiche freedesktop, non un desktop in
particolare: ciò che funziona su Omarchy/Hyprland funziona anche su GNOME, KDE, Xfce.

Ogni scelta qui sotto ha un test che ha fallito prima di essere vera (visto rosso, poi verde) e, per le guardie
critiche, una mutazione vista rossa.

## 3. Software Hub

### 3.1 Il catalogo dice come si chiama il programma su Linux

Tre campi nuovi, accanto a quelli di Windows, nella voce del catalogo (`software.json`), nel database (**V47**,
additiva) e nell'API (`SoftwareRequest`/`SoftwareResponse`, campi opzionali):

- `linuxExecutable`: un comando cercato sul `PATH` (`code`, `claude-desktop`) o un percorso assoluto, con i segnaposto
  `%NOME%` come la colonna di Windows (`%HOME%/bin/servizio.sh`);
- `linuxExecutableArgs`: i suoi argomenti, come `executableArgs`;
- `linuxDesktopId`: la voce dell'applicazione freedesktop (il nome del file senza `.desktop`, es.
  `com.anthropic.Claude`): l'equivalente Linux dell'AppID del menu Start.

V47 li riempie per i programmi spediti che hanno una build Linux (Antigravity, VS Code, IntelliJ, PyCharm, WebStorm,
NetBeans, Warp, Codex, Claude Desktop, Ollama, MySQL Workbench, Postman, VirtualBox, Docker Desktop, draw.io, Blender),
**solo dove l'operatore non ha già scritto qualcosa per Linux**, e muove la `version` della riga (un ETag letto prima
non può cancellarli in silenzio). I programmi solo Windows (Visual Studio, Notepad++) o senza build Linux (ChatGPT,
Kimi, Verdent, Devin, Antigravity IDE) non ne ricevono: su Linux sono «non installati», che è vero. Un programma che esiste solo su Linux
(`gedit`) è una voce desktop come le altre: `software_launch_target_check` (V12) e la validazione del servizio accettano
anche `linuxExecutable` o `linuxDesktopId`, e `software_file_args_check` (V41) un eseguibile solo Linux. Entrambi i
vincoli sono più larghi di prima, quindi ogni riga esistente li rispetta; su Windows una voce solo Linux è «non
installata», e nessuno legge le colonne nuove.

### 3.2 Rilevamento

Su Linux, nell'ordine: il `linuxExecutable` (sul `PATH` se è un nome semplice, che deve essere **eseguibile**; oppure il
percorso risolto); poi la voce `linuxDesktopId` cercata come dice la *Desktop Entry Specification* — `$XDG_DATA_HOME/
applications`, poi ogni cartella di `$XDG_DATA_DIRS` (default `/usr/local/share:/usr/share`), vince il primo file —
scartata se `Hidden=true` o se il suo `TryExec` non c'è; infine, solo se il catalogo non dice niente per Linux,
l'eseguibile di Windows **se è un nome semplice** (`docker`, `openclaw`): è lo stesso comando su entrambi. Fuori da
Windows e Linux il rilevamento resta `UNKNOWN`, come prima.

### 3.3 Avvio

`LaunchPlan` resta l'unico posto che decide che cosa si esegue (ADR-019, invarianti I1–I6 invariate: programma dal
catalogo, solo cartella/file come argomento, nessuna shell, il web nel browser, l'interruttore `aicos.launcher.enabled`).
Su Linux:

- **desktop**: il `linuxExecutable` con i suoi argomenti; altrimenti `gtk-launch <linuxDesktopId>`; altrimenti
  «non installato». L'AppID e `explorer.exe shell:AppsFolder` restano di Windows;
- **CLI**: nel terminale dell'host. Si usa `$TERMINAL` se è un emulatore conosciuto, poi il primo trovato sul `PATH` fra
  `xdg-terminal-exec`, kitty, foot, alacritty, ghostty, wezterm, konsole, gnome-terminal, xfce4-terminal, xterm; ognuno
  con il suo modo di dire la cartella (`--dir=`, `--working-directory`, `--cwd`…) e il comando. Nessuno trovato: un
  rifiuto che li elenca;
- **link di un'app** (ADR-040): `xdg-open <url>`;
- il processo parte in una sessione sua (`setsid`, se c'è), con lo stdin da `/dev/null`: chiudere il backend non chiude
  i programmi aperti, come su Windows.

«Apri con» passa il file solo a un eseguibile del catalogo: su Linux un eseguibile assoluto regolare e
eseguibile; gli script di Windows (`.cmd`, `.ps1`, `.vbs`…) mai, come prima.

## 4. Terminale integrato

Su Linux la shell offerta è **la shell di login** dell'operatore (`$SHELL` se è un eseguibile assoluto, altrimenti
`/bin/bash`, `/bin/sh`), chiave `shell`, nome «Shell (bash)»; Claude Code e OpenCode restano. PowerShell resta la
shell di Windows. Il pseudo-terminale (pty4j) e il socket non cambiano.

## 5. Esplora file

`LinuxDesktopShell`, scelto da `DesktopConfiguration` su Linux:

- **Sposta nel Cestino**: il cestino della home della *Trash Specification 1.0* (`$XDG_DATA_HOME/Trash`, default
  `~/.local/share/Trash`): il nome si riserva creando `info/<nome>.trashinfo` (`CREATE_NEW`, poi `nome.2`, `nome.3`…),
  con `Path=` URL-codificato e `DeletionDate=`; poi lo spostamento atomico, o — su un altro disco — la copia
  (attributi, collegamenti come collegamenti) e solo dopo la rimozione dell'originale. Una copia fallita non lascia
  niente nel Cestino e l'originale resta dov'era; una rimozione rimasta a metà lo dice. Si ripristina dal file manager
  come ogni altro file cestinato. Rifiutato: il Cestino stesso, una cartella che lo contiene, una cartella non
  scrivibile;
- **Mostra nel file manager**: `org.freedesktop.FileManager1.ShowItems` sul bus di sessione (`busctl --user`), che
  seleziona il file; se nessun file manager risponde, `xdg-open` sulla cartella. Con il launcher spento: rifiutato, come
  su Windows.

Le frasi del backend nominano il desktop com'è: «Cestino» e «file manager» su Linux, «Cestino di Windows» ed «Esplora
risorse» su Windows (`DesktopShell.trashName()`/`fileManagerName()`, default di Windows).

## 6. Ecosistema all'avvio

- **Ollama**: su Linux `ollama serve` (V47). Open WebUI e LiteLLM partono con i loro comandi semplici (`docker start …`),
  che sono gli stessi su Linux.
- «È già aperto?» (`ProcessProbe`, ADR-028 §1): i launcher generici di Linux (`sh`, `bash`, `python3`, `node`, `java`,
  `docker`, `setsid`, `xdg-open`, `gtk-launch`, `flatpak`…) non sono mai una prova, come `powershell.exe` su Windows; un
  comando trovato tramite un collegamento si riconosce dal file a cui punta (è quello che Linux riporta).
- Il pannello mostra il comando che **questo** host eseguirebbe e, su Linux, il campo «Comando su Linux» modifica
  `linuxExecutable`/`linuxExecutableArgs` senza toccare quelli di Windows.
- **3D Omniverse non è portabile così com'è**: parte con `powershell.exe -File %USERPROFILE%\3D Omniverse\start.ps1`
  e un virtualenv di Windows. Resta senza campi Linux; l'operatore può scrivere il suo comando Linux nel pannello
  quando ne avrà uno (TD-101).

## 7. Consumi e Knowledge Hub

Le cartelle per utente seguono la *XDG Base Directory Specification* (`UserDataFolders`): le impostazioni in
`$XDG_CONFIG_HOME` (default `~/.config`), i dati locali in `$XDG_DATA_HOME` (default `~/.local/share`); su Windows
`%APPDATA%` e `%LOCALAPPDATA%` come prima. Così Antigravity (`~/.config/Antigravity`), Claude Desktop
(`~/.config/Claude`) e le CLI cercate dal Knowledge Hub si trovano dove le installano i loro pacchetti Linux. Le
proprietà `aicos.usage.antigravity-home`, `aicos.usage.antigravity-ide-home`, `aicos.hub.app-data`,
`aicos.hub.local-app-data` continuano a vincere. I messaggi che indicano il file dei segreti dicono `~/.aicos/local.env`
su Linux, `%USERPROFILE%\.aicos\local.env` altrove.

## 8. La console sa dove gira

`GET /api/host` (autenticato) risponde `{ platform, terminal, trash, fileManager }`: la piattaforma, il terminale dove
si aprono le CLI («Windows Terminal», «Alacritty», «Terminale predefinito» per `xdg-terminal-exec`, o `null`), il nome
del cestino e del file manager. La console (`useHost`) li usa nel Terminale, in OpenClaw, nell'esplora file, nel
pannello dell'ecosistema e nel Software Hub (su Linux mostra la voce dell'applicazione invece dell'AppID). Finché
l'host non risponde, o se non risponde, i nomi sono quelli di Windows: su Windows la console non cambia neanche per un
istante. Il suggerimento della pagina di accesso, che precede la sessione, nomina entrambe le cartelle.

## 9. Che cosa non cambia su Windows

- I rami di Windows di rilevamento, avvio, terminale, Cestino, consumi e Knowledge Hub sono gli stessi; i loro test
  preesistenti passano senza modifiche.
- V47 aggiunge colonne che Windows non legge e allarga un vincolo; nessun dato di Windows è riscritto.
- I testi della console e del backend su Windows sono identici, parola per parola.
- Il lavoro è in un clone nella home di Linux (`~/code/Ai-Company-OS-linux`), su un branch suo: la cartella condivisa con
  Windows non ha cambiato branch né file.

## 10. Non portabile, o rimandato (debiti)

- **TD-101** — 3D Omniverse si avvia solo su Windows (§6).
- **TD-102** — Le icone dei programmi su Linux non si leggono: `HostSoftwareIcons` estrae l'icona dall'eseguibile con
  PowerShell; su Linux la voce `.desktop` ha un `Icon=` (un nome del tema o un percorso) da risolvere nel tema
  `hicolor`. La console mostra l'iniziale, come per un programma senza icona.
- **TD-103** — I testi descrittivi del catalogo (`purpose`, `configuration`, `howItWorks` dei target di esecuzione)
  dicono «Windows Terminal»: sono dati del catalogo, uguali per tutti gli host; renderli dipendenti dall'host
  cambierebbe il catalogo di Windows.

## 11. Verifica

Vedi la sezione PHASE 38 di `.company-os/PROJECT_STATE.md`: suite, mutazioni e la verifica dal vivo su Omarchy.
