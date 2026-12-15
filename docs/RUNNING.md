# Running AI Company OS locally

Stato attuale (2026-09-25): **control plane** Spring Boot + PostgreSQL, porta **8081**, con utenti,
ruoli e sessioni (ADR-024); **AI Engine** Python (ADR-015, §2b); **console dell'ecosistema** React
(ADR-017, §2c); Software Hub, workspace, Master Orchestrator, agenti con legame Agente → Modello →
Provider → Execution Target, handoff senza API, skill come file, terminale integrato, avvio
coordinato dell'ecosistema, costi e budget (ADR-018…032, `.company-os/ROADMAP_V2.md` §5).

## 0. Tutto insieme, in un comando

```powershell
.\scripts\start-dev.ps1                         # database 'aicompany'
.\scripts\start-dev.ps1 -Database aicompany_try # un clone, per non toccare i dati
```

Avvia PostgreSQL, l'AI Engine, il backend (`dev`) e la console, ciascuno nella propria finestra, poi
apre gli URL: console `http://localhost:5173`, backend `http://localhost:8081`, engine
`http://127.0.0.1:8090`. ⚠️ Su un database dietro la testa dello stream il backend applica le
migrazioni mancanti all'avvio (compresa `V8`, l'unica distruttiva, autorizzata il 2026-09-19):
per provare senza toccare i dati, clonare prima (vedi l'intestazione dello script).

## 0b. Il percorso completo, dalla console

0. **Accedi** come `admin` con la password del file `%USERPROFILE%\.aicos\local.env`
   (`.\scripts\init-local-secrets.ps1 -Show`), poi cambiala da *Account e sicurezza*.
1. **Progetti → Nuovo progetto**: tipologia, dettagli, stack proposto, cartella e livello di
   Human-in-the-Loop. La cartella viene preparata con `MASTER_PROMPT.md`, `AGENTS.md`, `CLAUDE.md`,
   `docs/`, `tasks/`, `references/`, `.aicos/` (nessun file esistente viene sovrascritto).
2. **Master Prompt**: brainstorming con ChatGPT Classic (pulsante nella scheda), incolla il MASTER
   PROMPT, salva. Le immagini di riferimento si aggiungono o si incollano (Ctrl+V) in *Reference*.
3. **Piano**: «Genera piano» con un modello locale (misurato: ~13 min col 9B, a stadi) oppure
   «Pianifica con Claude Code» e poi «Importa .aicos/plan.json».
4. **Approva** la fase (o il piano intero): prima nessuna task parte (`409 phase-not-approved`).
5. **Agenti**: ogni agente mostra Agente → Modello → Provider → Execution Target; nell'editor
   scegli dove lavora (AI Engine, Claude Code, Codex, OpenCode, un IDE agentico…) e con quale modello,
   vedi cosa è ancora «iniziale» e cosa hai modificato, ripristini la configurazione iniziale.
6. **Task**: «Assegna agente» mostra COSA → A CHI → CON QUALE MODELLO → ATTRAVERSO; il pannello
   **Master Orchestrator** propone il target dell'agente. Esegui con l'AI Engine oppure «Prepara e
   apri»: cartella, documento della task, regole dello strumento e pacchetto di handoff vengono
   scritti, lo strumento si apre, il prompt è negli appunti. Claude Code si apre nel terminale
   (CLI) oppure **nell'app desktop**: Claude Desktop apre una sessione Code sulla cartella con il
   prompt già scritto (ed è anche negli appunti), chiede di confermare la cartella e aspetta che tu invii.
   Prima di aprire, **«Verifica prima della consegna»** dice per quello strumento che cosa troverà l'agente —
   contesto, skill e knowledge (e la loro copia nella cartella dello strumento, con «Copia nello strumento»),
   MCP, modello, software — ogni voce ok, avviso o bloccante; con un bloccante «Prepara e apri» resta spento
   (PHASE 36). Il prompt da incollare a mano porta l'agente al pacchetto; se la task non è stata consegnata,
   l'agente chiede la consegna. La consegna scrive anche, dove mancano, i file che ogni strumento legge —
   `AGENTS.md`, `CLAUDE.md`, `GEMINI.md` — porta all'agente le skill, knowledge e MCP adottati dal progetto,
   dopo le sue, e aggiorna i testi che AI Company OS aveva scritto in un progetto iniziato prima (copia in
   `.aicos/upgrades/`).
7. **Review**: «Accetta e completa» o «Richiedi modifiche», con nota.
8. Altro: **Knowledge Hub** (tutte le skill e knowledge della libreria, di Claude Code, Claude Desktop,
   Codex e delle altre app, divise per app e tipologia; marketplace; copie sincronizzate; aggiornamenti —
   ADR-036), **Terminale** (admin: le shell restano attive mentre usi le altre schede e anche se
   ricarichi la pagina, che le riaggancia; quelle di altre schede del browser sono «In background»;
   finiscono chiudendo la scheda nella console, uscendo, o dopo 24 ore staccate — ADR-029 §5),
   **Codice** nel progetto (grafo), **Consumi** (quote, costi e budget), **Impostazioni** (utenti,
   registro di sicurezza, ecosistema all'avvio), eliminazione di progetti e task (admin, digitando
   il nome).

All'avvio del control plane partono anche Ollama, Open WebUI e 3D Omniverse, se non sono già attivi
(*Impostazioni → Ecosistema all'avvio*). Open WebUI è il container Docker `open-webui` su
**localhost:3000** — lo stesso che 3D Omniverse mostra nella scheda ChatLLM — e si apre nella console
da **Chat LLM**; se il container è fermo viene avviato con `docker start open-webui` (serve Docker
Desktop attivo). Il nome del container e l'indirizzo si cambiano da *Configura*.

## 0c. Su Linux (PHASE 38, ADR-048)

Il control plane gira anche su Linux (provato su Omarchy/Hyprland) con le stesse funzioni del desktop, scelte dal
sistema operativo; su Windows non cambia nulla.

| Funzione | Su Linux |
|---|---|
| Software Hub | trova i programmi dal loro comando sul `PATH` (`linuxExecutable`) o dalla voce `.desktop` (`linuxDesktopId`) e li apre con il comando o con `gtk-launch`; i link delle app con `xdg-open`. Serve `gtk-launch` (pacchetto `gtk3`) per le voci senza comando |
| Strumenti a riga di comando | si aprono nel terminale dell'host: `$TERMINAL`, se è un emulatore conosciuto, poi `xdg-terminal-exec`, kitty, foot, alacritty, ghostty, wezterm, konsole, gnome-terminal, xfce4-terminal, xterm |
| Terminale integrato | la shell di login (`$SHELL`), al posto di PowerShell |
| Esplora file | «Sposta nel Cestino» usa il Cestino freedesktop (`~/.local/share/Trash`), che il file manager ripristina; «Mostra nel file manager» usa `org.freedesktop.FileManager1` (`busctl`), altrimenti `xdg-open` sulla cartella |
| Ecosistema all'avvio | Ollama parte con `ollama serve`, Open WebUI e LiteLLM con `docker start …`. **3D Omniverse no**: il suo avvio è uno script PowerShell (TD-101); un comando Linux si scrive da *Configura* → «Comando su Linux» |
| Consumi e Knowledge Hub | le cartelle delle app in `~/.config` e `~/.local/share` (o `$XDG_CONFIG_HOME`, `$XDG_DATA_HOME`) |

Il file dei segreti è `~/.aicos/local.env`. Docker deve essere raggiungibile dal processo del backend: dopo
`usermod -aG docker $USER` serve un nuovo accesso (o, per una volta, `newgrp docker`), altrimenti i test con
Testcontainers e l'avvio di Open WebUI falliscono. I test del backend si lanciano allo stesso modo:
`newgrp docker <<< './mvnw test'` finché il gruppo non è attivo nella sessione.

## 0d. Windows e Linux sullo stesso PC: il passaggio di consegne del database (PHASE 39, ADR-049)

In dual boot i due sistemi usano lo stesso codice e gli stessi progetti, perché Linux li apre sul disco di Windows. Il
database invece è uno per sistema, ognuno nel suo PostgreSQL. Il database passa dall'uno all'altro con un **passaggio
di consegne** nella cartella `.aicos` di Windows (`handoff`): chi si ferma consegna, chi parte prende.

- **Windows**: `.\scripts\start-dev.ps1` prende la consegna di Linux prima del control plane e lascia un processo
  nascosto che consegna ogni minuto e quando il control plane si ferma. Prima di riavviare in Linux:
  `.\scripts\stop-dev.ps1`, che ferma tutto e consegna subito.
- **Linux**: lo stesso con `scripts/db-handoff.sh`: `in` prima del control plane, `watch` mentre gira, `out`
  all'arresto e allo spegnimento. `AICOS_HOME` deve essere la `.aicos` di Windows,
  `/mnt/windows/Users/<utente>/.aicos`, così segreti, libreria e istantanee sono gli stessi.

Le cartelle dei progetti passano da `C:\Users\<utente>\…` a `/mnt/windows/Users/<utente>/…` e ritorno, sotto la
cartella che contiene `AICOS_HOME` (`AICOS_HANDOFF_ROOT` per un'altra). Le sessioni non passano: dopo il cambio di
sistema si accede di nuovo.

```bash
scripts/db-handoff.sh status          # Windows: .\scripts\db-handoff.ps1 status
```

**Conflitto.** Succede se un sistema si spegne senza consegnare una modifica e poi l'altro modifica e consegna. In
quel caso lo script esce con 3 e non cambia nulla, e l'avvio prosegue con il database del sistema. Si tiene uno dei
due, a control plane fermo:
- `use-shared` prende l'altro; questo database resta come `aicompany_prev_…`;
- `keep-local` consegna questo; l'altro resta come file `replaced-…` nella cartella `handoff`.

**Allo spegnimento di Linux**, un'unità systemd consegna prima che Docker e il disco di Windows si fermino:

```ini
# /etc/systemd/system/aicos-handoff.service, poi: sudo systemctl enable --now aicos-handoff.service
[Unit]
Description=AI Company OS: hand the database over to Windows at shutdown (ADR-049)
After=docker.service
RequiresMountsFor=/mnt/windows

[Service]
Type=oneshot
RemainAfterExit=yes
User=<utente>
SupplementaryGroups=docker
Environment=AICOS_HOME=/mnt/windows/Users/<utente>/.aicos
ExecStart=/usr/bin/true
ExecStop=/bin/bash /mnt/windows/Users/<utente>/AI-Company-OS/scripts/db-handoff.sh out
TimeoutStopSec=120

[Install]
WantedBy=multi-user.target
```

Su Windows l'**avvio rapido** va spento (`powercfg /h off`, da amministratore). Altrimenti Windows lascia il disco in
ibernazione, Linux lo monta in sola lettura e non può consegnare.

Collaudo, su database di prova che lo script crea e toglie (il database vero è solo letto):
`scripts/db-handoff-test.sh` per bash; `pwsh scripts/db-handoff-test.ps1` per lo script di Windows contro quello di
Linux.

## Prerequisiti
- JDK 21
- Docker Desktop in esecuzione (il daemon deve essere attivo, non solo installato)
- Nessuna installazione di Maven: si usa il wrapper `./mvnw`

## 1. Avviare il database

Dalla radice del repository:

```bash
docker compose up -d
```

Questo avvia PostgreSQL 17 sulla porta `5432`, **vincolata a `127.0.0.1`**: il backend non ha ancora autenticazione, quindi il database non deve essere raggiungibile dalla rete.

I dati vivono nel volume Docker `aicompany_postgres_data` e sopravvivono alla ricreazione del container.

Configurazione opzionale: copiare `.env.example` in `.env` e modificarlo. Senza `.env` valgono i default locali del `docker-compose.yml`. **Il file `.env` non va committato.**

Verifica dello stato:

```bash
docker compose ps
```

## 2. Avviare il backend

```bash
cd backend
./mvnw spring-boot:run
```

⚠️ **`BUILD SUCCESS` di `spring-boot:run` non significa che l'applicazione sia partita.** Con
`spring-boot-devtools` sul classpath un fallimento di avvio avviene sul thread
`restartedMain` e Maven esce comunque con codice `0`. Per uno smoke test affidabile,
disattivare il restart nella JVM — il flag nel file properties non basta:

```bash
cd backend
./mvnw -B spring-boot:run "-Dspring-boot.run.jvmArguments=-Dspring.devtools.restart.enabled=false"
```

Così un errore di avvio produce `BUILD FAILURE` ed exit code `1`. Non usare l'exit code di
`spring-boot:run` come prova di readiness in nessuno script.

Il profilo di default è `dev`. All'avvio Flyway applica le migrazioni e, solo in `dev`, il seed dimostrativo di tre agent.

L'applicazione risponde su `http://localhost:8081`.

### Prima di tutto: accesso e credenziali (PHASE 15, ADR-024)

**Ogni rotta `/api/**` risponde `401` senza un bearer token valido.** Le persone entrano con
utente e password; le macchine (script, automazioni) possono usare un token di servizio.

**L'account Admin.** Al primo avvio su un database senza admin, il control plane crea l'utente
`admin`:

| Situazione | Password iniziale |
|---|---|
| `AICOS_ADMIN_PASSWORD` impostata (ambiente o file locale dei segreti) | quella |
| nessuna password configurata | generata a caso e scritta **solo** in `%USERPROFILE%\.aicos\admin-initial-password.txt`; al primo accesso la console chiede di cambiarla |

Il file locale dei segreti è `%USERPROFILE%\.aicos\local.env` (fuori dal repository). Lo crea
`scripts\init-local-secrets.ps1` — lo chiama `start-dev.ps1` — con una password admin casuale e un
token casuale condiviso fra control plane e AI Engine. Il backend lo importa
(`spring.config.import` in `application-dev.properties`), l'engine lo legge da sé; le variabili
d'ambiente vincono sempre sul file.

```powershell
.\scripts\init-local-secrets.ps1 -Show    # mostra utente e password admin iniziali
```

- **Cambiare la password**: console → menu utente → *Account e sicurezza*. Le altre sessioni si
  chiudono. Regole: almeno 12 caratteri, al massimo 72 byte (limite di BCrypt), niente nome utente.
- **Password dimenticata**: metti la nuova password in `AICOS_ADMIN_PASSWORD` (nel file locale o
  nell'ambiente), avvia una volta il backend con `AICOS_ADMIN_RESET=true`, poi togli la variabile.
- **Altri utenti**: un admin li crea da *Impostazioni → Utenti* (ruolo `OPERATOR` o `ADMIN`).

**Dall'API**:

```bash
TOKEN=$(curl -s http://localhost:8081/api/auth/login -H 'Content-Type: application/json'   -d '{"username":"admin","password":"<la tua password>"}' | jq -r .token)
curl -i http://localhost:8081/api/projects -H "Authorization: Bearer $TOKEN"
curl -X POST http://localhost:8081/api/auth/logout -H "Authorization: Bearer $TOKEN"
```

| Aspetto | Comportamento |
|---|---|
| Password | solo hash BCrypt (costo 12) |
| Sessione | token casuale di 256 bit, conservato solo come SHA-256; scade dopo 8 h di inattività o 72 h in assoluto (`aicos.security.session.idle` / `.lifetime`); logout, cambio password e disattivazione la revocano |
| Tentativi | 5 password errate bloccano l'account per 15 minuti; al massimo 20 tentativi al minuto per indirizzo |
| Ruoli | `OPERATOR` lavora; `ADMIN` in più gestisce utenti, legge il registro di sicurezza, elimina progetti e task, usa il terminale |
| Registro | accessi, errori, blocchi, cambi di password, accessi negati, eliminazioni: tabella `security_events` e logger `aicos.security`; mai password né token |
| Risposte | stessa risposta per utente inesistente e password errata; `Cache-Control: no-store` sul login; `Content-Security-Policy: default-src 'none'`, `X-Content-Type-Options`, `Referrer-Policy: no-referrer` |

**Token di servizio** (opzionali, per script): `aicos.security.api-tokens.<nome>=<token>`, o
`AICOS_OPERATOR_TOKEN` per il nome `operator`. Nessun default: se non è impostato, nessuna macchina
può chiamare. Ruolo `OPERATOR`, salvo `aicos.security.api-token-roles.<nome>=ADMIN`. Un token più
corto di 16 caratteri, o lo stesso token sotto due nomi, impediscono l'avvio.

Le uniche rotte pubbliche oltre ai due accessi (`POST /api/auth/login`, `POST /api/auth/session`) sono
`GET /actuator/health`, che risponde soltanto `{"status":"UP"}`, e la stretta di mano del terminale (con il
suo biglietto). Un token sbagliato riceve **esattamente** la stessa risposta di un token assente.

**La console e il cookie di sessione (TD-53, ADR-024 revisione PHASE 32)**: la console entra con
`POST /api/auth/session`, che mette il token di sessione in un cookie `HttpOnly`, `SameSite=Strict`,
`Path=/api` (`aicos_session_<porta>`) e le restituisce solo l'utente e un token anti-CSRF; nessuno script
vede il token. Ogni scrittura con il cookie porta `X-AICOS-CSRF`, altrimenti `403 csrf-rejected`.
`GET /api/auth/session` dà utente e token anti-CSRF del cookie (una scheda nuova entra da sola); il logout
scade il cookie. **Console e control plane devono avere lo stesso nome host** (`localhost` con
`localhost`, `127.0.0.1` con `127.0.0.1`): altrimenti il browser non rimanda il cookie, e la console lo dice
all'accesso. Script e servizi continuano a usare il token `Bearer` di `/api/auth/login`.

Negli esempi qui sotto l'header `Authorization` è **sottinteso**.

### Rete e browser (TASK-014)

- In `dev` il backend ascolta **solo su `127.0.0.1`**, come il database. `SERVER_ADDRESS=0.0.0.0`
  lo apre deliberatamente.
- **CORS**: un browser può chiamare l'API solo dalle origini in `aicos.cors.allowed-origins`
  (`AICOS_CORS_ALLOWED_ORIGINS`). In `dev` il default è il dev server di Vite
  (`http://localhost:5173`, `http://127.0.0.1:5173`); in `prod` **nessuna**. `*` e valori che non
  sono origini (`scheme://host[:port]`) **impediscono l'avvio**.
- La policy espone `ETag` e `Location` e accetta `If-Match` e `X-AICOS-CSRF`: senza, una pagina potrebbe
  leggere ma mai scrivere. Richieste *credentialed* (il cookie di sessione della console) **solo dalle
  origini dichiarate** (TD-53).

### Poi: ogni mutazione richiede `If-Match`

**Se una richiesta di scrittura su una risorsa esistente risponde `428`, non è un errore del
server: manca l'header.** È il protocollo P0–P4 di ADR-009, e vale per **tutte e tre** le
risorse.

Il ciclo è sempre lo stesso: si legge la risorsa singola, si prende l'`ETag` dalla risposta, lo si
rimanda in `If-Match`.

```bash
# 1. leggere, e tenere l'ETag
curl -i http://localhost:8081/api/tasks/1
# ... HTTP/1.1 200
# ... ETag: "0"

# 2. scrivere, citandolo
curl -i -X PUT http://localhost:8081/api/tasks/1/project \
  -H 'Content-Type: application/json' -H 'If-Match: "0"' \
  -d '{"projectId":1}'
```

| Risposta | Significato |
|---|---|
| `428` | `If-Match` assente. Leggere la risorsa e riprovare |
| `412` | L'`ETag` inviato è **stantio**: qualcun altro ha scritto nel frattempo. Rileggere |
| `400` | L'`If-Match` è illeggibile, oppure è `*` |

I **listati non portano `ETag`** (è un limite dichiarato, TD-33): per scrivere si legge sempre la
risorsa singola. `POST` e le mutazioni riuscite restituiscono l'`ETag` nuovo, quindi una sequenza
di scritture non ha bisogno di rileggere ogni volta.

### Task

| Endpoint | Descrizione |
|---|---|
| `GET /api/tasks` | elenco. Filtro facoltativo `?status=OPEN\|IN_PROGRESS\|DONE`. **Senza `ETag`** |
| `GET /api/tasks/{id}` | una task, **con `ETag`** — il percorso canonico per ottenerlo |
| `POST /api/tasks` | creazione (`201` + `Location` + `ETag`) |
| `PUT /api/tasks/{id}` | sostituisce **titolo, descrizione, priorità**. Non lo stato né le associazioni. **`If-Match`** |
| `PUT /api/tasks/{id}/project` | assegna o sposta di progetto. **`If-Match`** |
| `PUT /api/tasks/{id}/agent` | assegna o cambia agente. **`If-Match`** |
| `POST /api/tasks/{id}/start` | `OPEN → IN_PROGRESS`. Richiede un agente **attivo**. **`If-Match`** |
| `POST /api/tasks/{id}/complete` | `IN_PROGRESS → DONE`. **`If-Match`** |
| `POST /api/tasks/{id}/stop` | `IN_PROGRESS → OPEN`. **`If-Match`** |
| `POST /api/tasks/{id}/reopen` | `DONE → OPEN`. **`If-Match`** |

Il `PUT` sulla task riguarda i soli dettagli: le due associazioni sono sotto-risorse, e lo stato si
muove lungo archi. Eliminare una task è un atto dell'admin: vedi «Eliminare» più sotto (ADR-027).

```bash
curl -i -X POST http://localhost:8081/api/tasks -H 'Content-Type: application/json' \
  -d '{"title":"Primo task","description":"descrizione","status":"OPEN","priority":"HIGH"}'
```

`status` ha un **vocabolario chiuso**: `OPEN`, `IN_PROGRESS`, `DONE`, confrontati
**esattamente** — `"open"` è rifiutato quanto `"banana"`, con `400` e il campo nominato in
`errors.status` (ADR-011). Anche `priority` ha un **vocabolario chiuso** da TASK-016: `LOW`,
`MEDIUM`, `HIGH`, con le stesse regole.

**Lo `status` si cambia solo lungo i quattro archi qui sopra** (ADR-014, da TASK-015): ogni altra
coppia è `409 illegal-task-state-transition`, e non esiste un `PUT` su `status`. `start` senza
agente è `409 unassigned-task-cannot-start`; con un agente inattivo `409
inactive-agent-cannot-receive-tasks`. Un task in un progetto archiviato non si muove.

`projectId` e `agentId` sono facoltativi nel corpo della `POST`: se presenti e rifiutati, **la
task non viene creata affatto**.

### Progetti

| Endpoint | Descrizione |
|---|---|
| `GET /api/projects` | elenco. Filtro facoltativo `?status=ACTIVE\|ARCHIVED`; **senza filtro include gli archiviati** |
| `GET /api/projects/{id}` | un progetto, con `ETag` |
| `POST /api/projects` | creazione (`201` + `Location` + `ETag`) |
| `PUT /api/projects/{id}` | aggiorna i campi descrittivi. **`If-Match`** |
| `POST /api/projects/{id}/archive` | archivia. **`If-Match`** |
| `POST /api/projects/{id}/restore` | ripristina. **`If-Match`** |
| `GET /api/projects/{projectId}/tasks` | le task del progetto. Un progetto inesistente è `404`, non una lista vuota |

**Archiviare è il gesto reversibile** (ADR-004); eliminare per davvero è un atto dell'admin (ADR-027,
«Eliminare» più sotto). Un progetto `ARCHIVED` non riceve task nuove e le task che contiene **non si
spostano** — `409` in entrambi i casi. Le **letture** restano aperte: archiviare non rende illeggibile
la storia.

### Agent

| Endpoint | Descrizione |
|---|---|
| `GET /api/agents` | elenco. Filtro facoltativo `?active=true\|false` |
| `GET /api/agents/{id}` | un agent, con `ETag` |
| `POST /api/agents` | creazione (`201` + `Location` + `ETag`) |
| `PUT /api/agents/{id}` | aggiorna. **`If-Match`** |
| `POST /api/agents/{id}/deactivate` | disattiva (reversibile). **`If-Match`** |
| `POST /api/agents/{id}/activate` | riattiva. **`If-Match`** |
| `DELETE /api/agents/{id}` | elimina per davvero (PHASE 30): admin, **`If-Match`**, `204`. Vedi «Eliminare» |

Da TASK-020 un agente ha un campo facoltativo **`model`** (id dell'engine, per esempio
`ollama:qwen3.5:4b`): è il modello delle sue run. Il `PUT` lo sostituisce come ogni dettaglio.
| `GET /api/agents/{agentId}/tasks` | le task dell'agent |

Il nome è **unico senza distinzione di maiuscole**, imposto dal database. Un agent disattivato
non riceve lavoro nuovo (`409`), ma **le task che già tiene restano pienamente riassegnabili** —
è deliberato (ADR-010 D3): è proprio il momento in cui bisogna poterle dare a qualcun altro.

La risposta porta **due** campi di ciclo di vita, `active` (booleano) e `status`
(`ACTIVE`/`INACTIVE`), e continua a portarli entrambi. Da `V8` quello memorizzato è `status` e
`active` è derivato — prima era l'inverso — ma **il JSON è identico** e il filtro resta
`?active=true|false`. ADR-012 §4.

### Run: un agente esegue un task (PHASE 6, ADR-016)

Richiede l'**AI Engine** in esecuzione (§2b). Il backend in `dev` lo cerca su
`http://127.0.0.1:8090` con il token `dev-engine-token-change-me` (`AICOS_ENGINE_URL`,
`AICOS_ENGINE_TOKEN`; in `prod` obbligatori).

| Endpoint | Descrizione |
|---|---|
| `POST /api/tasks/{id}/runs` | lancia una run. **`If-Match` del task.** Corpo facoltativo `{"model":"ollama:qwen3.5:4b"}`. `202` + `Location` |
| `GET /api/runs/{id}` | la run: `status` `QUEUED` → `RUNNING` → `SUCCEEDED`/`FAILED`, prompt inviati, output, token, latenza |
| `GET /api/tasks/{id}/runs` | le run del task, la più recente per prima |

- Il task deve avere un agente **attivo**, non essere `DONE` né in un progetto archiviato; una sola
  run non finita per volta (`409 task-run-in-progress`).
- Un task `OPEN` lanciato diventa `IN_PROGRESS`. **Una run riuscita non completa il task**:
  l'operatore legge l'output e usa `POST /api/tasks/{id}/complete`.
- Modello: quello chiesto al lancio, altrimenti quello dell'agente (`model` nell'agente), altrimenti
  il default dell'engine (`echo:default`, deterministico).
- Una run fallita dice perché in `failureType`: il problema dell'engine inoltrato
  (`urn:ai-company-os:engine:problem:*`) o uno del control plane
  (`urn:ai-company-os:run-failure:engine-unreachable|engine-timeout|engine-protocol|interrupted|rejected|internal`).
- All'avvio, le run rimaste `QUEUED`/`RUNNING` da un processo precedente sono fallite `interrupted`.

```bash
ETAG=$(curl -si http://localhost:8081/api/tasks/7 -H "Authorization: Bearer $TOKEN" | grep -i etag | awk '{print $2}' | tr -d '\r')
curl -s -X POST http://localhost:8081/api/tasks/7/runs -H "Authorization: Bearer $TOKEN" -H "If-Match: $ETAG"
curl -s http://localhost:8081/api/runs/1 -H "Authorization: Bearer $TOKEN"
```

### Routing: quale agente per quale lavoro (TD-08)

| Endpoint | Descrizione |
|---|---|
| `GET /api/tasks/{id}/agent-suggestions` | gli agenti **attivi** ordinati per affinità col task, con `score` e `matchedTerms` |
| `POST /api/routing/suggestions` | lo stesso per testo libero: `{"text":"..."}` |

Lessicale e deterministico: suggerisce, non assegna. `POST /api/orchestrator` (il placeholder) è
stato **rimosso** da TASK-020.

### Blueprint di un progetto (PHASE 28, ADR-033)

I componenti del progetto (classi, servizi, endpoint, entità, tabelle, componenti React, test…) e le
relazioni fra loro, **letti dal codice** (Java con AST; TypeScript/JavaScript con il compilatore di TypeScript
sotto Node.js e Python con il suo `ast` quando ci sono — `AICOS_NODE`, `AICOS_TYPESCRIPT`, `AICOS_PYTHON` —
altrimenti lessicali; SQL lessicale) e **modificabili**. Nessun endpoint scrive un file sorgente: ciò che toccherebbe il codice diventa una
*Proposed Code Change*, e accettarla crea una task. Nella console: scheda **Blueprint** del progetto.

| Endpoint | Descrizione |
|---|---|
| `GET /api/blueprint/vocabulary` | tipi di blocco (con famiglia, livello, sezione), relazioni (con famiglia), azioni AI |
| `GET /api/projects/{id}/blueprint` | blocchi, relazioni, posizioni (con la versione del layout), ultima scansione, metriche |
| `POST /api/projects/{id}/blueprint/scan` | legge la cartella del progetto e riconcilia; rispetta override e blocchi manuali |
| `GET /api/projects/{id}/blueprint/scans` | le ultime 10 scansioni |
| `GET /api/projects/{id}/blueprint/call-graph` | il call graph interprocedurale dell'ultima scansione: `com.acme.Type#metodo` → metodo invocato, con i blocchi (TD-58) |
| `POST /api/projects/{id}/blueprint/nodes` | blocco manuale (`201`, `ETag`); un percorso reale diventa `LINKED` |
| `GET` / `PUT` / `DELETE /api/projects/{id}/blueprint/nodes/{nodeId}` | leggere (con `ETag`), modificare, eliminare. **`If-Match`** |
| `POST …/nodes/{nodeId}/revert` · `/pseudocode` · `/expand` · `/collapse` | ripristinare i valori del codice, rigenerare lo pseudocodice, espandere i metodi in blocchi. **`If-Match`** |
| `GET …/nodes/{nodeId}/snippet[?full=true]` | l'estratto di codice del blocco (o il file intero) |
| `POST …/nodes/{nodeId}/ai-actions` | `{"action":"EXPLAIN_COMPONENT"}` e simili: crea una **task** con il contesto del blocco |
| `POST /api/projects/{id}/blueprint/edges` · `PUT`/`DELETE …/edges/{edgeId}` · `POST …/edges/{edgeId}/confirm` | relazioni manuali o proposte. **`If-Match`** sulle esistenti |
| `PUT /api/projects/{id}/blueprint/layout` · `POST …/layout/auto` | posizioni dei blocchi; layout automatico. **`If-Match`** sulla versione del layout |
| `GET` / `POST /api/projects/{id}/blueprint/proposals` · `POST …/proposals/{id}/accept\|reject` | Proposed Code Change: diff, motivo, conseguenze; accettare crea la task. **`If-Match`** |

- Un blocco **rilevato** non si elimina finché il codice lo contiene (`409 blueprint-derived-element`);
  nome, tipo, descrizione e pseudocodice si sovrascrivono (override), percorso e struttura no.
- Una scansione non riscrive i blocchi che il codice non ha cambiato: un Inspector aperto resta valido.
- Contesto per gli agenti: la scansione scrive `.aicos/BLUEPRINT.md`, che l'orchestratore propone alle
  task di codice accanto a `.aicos/CODE_GRAPH.md`.

```bash
curl -s -X POST http://localhost:8081/api/projects/1/blueprint/scan -H "Authorization: Bearer $TOKEN"
curl -s http://localhost:8081/api/projects/1/blueprint -H "Authorization: Bearer $TOKEN" | jq '.metrics'
```

### Eliminare (PHASE 20 e PHASE 30, ADR-027 e ADR-035)

Tutto ciò che si crea dalla console si elimina dalla console (ADR-035 §1, con le eccezioni motivate in
§9). Ogni eliminazione ha un'**anteprima** (`GET …/deletion`) con la stessa forma per ogni cosa —
`deletes`, `detaches`, `keeps`, `files`, `blockers`, `allowed` — calcolata con le regole che
l'eliminazione applica. Le eliminazioni nuove rispondono `204`; `409 deletion-blocked` quando qualcosa
dipende da ciò che si elimina e non si può scollegare, con le stesse frasi dell'anteprima.

| Endpoint | Chi | Note |
|---|---|---|
| `GET /api/agents/{id}/deletion` · `GET /api/agents/deletion?ids=1,2` | tutti | anteprima, `?subagents=DETACH\|DELETE&inProgress=BLOCK\|STOP` |
| `DELETE /api/agents/{id}?subagents=…&inProgress=…` | admin | **`If-Match`**. Task scollegate, run con il nome dell'agente, sottoagenti principali (default) o eliminati; lavoro in corso: blocca (default) o torna `OPEN` |
| `POST /api/agents/bulk-delete` `{agents:[{id,version}], subagents, inProgress}` | admin | tutti o nessuno: una versione vecchia è `412` per l'intera selezione |
| `GET /api/agent-templates/plan[?key=]` | tutti | che cosa un'installazione creerebbe e che cosa è già presente: non duplica mai |
| `DELETE /api/projects/{id}/references?path=references/…` | operatore | un file di `references/`; `404` se non c'è; `400` fuori da `references/` |
| `POST /api/projects/{id}/references/bulk-delete` `{paths:[…]}` | operatore | una selezione, tutta o niente; i file già spariti si saltano |
| `GET /api/handoffs/{id}/session` | tutti | la sessione OpenCode aperta da un handoff, dalla sua API locale su `127.0.0.1` (TD-49): stato, file cambiati, ultima risposta |
| `GET /api/projects/{id}/files/deletion?path=` · `DELETE /api/projects/{id}/files?path=` | operatore | un documento di `docs/`, `tasks/`, `.aicos/handoffs/` che nessun record usa |
| `GET /api/resources/{key}/deletion` · `DELETE /api/resources/{key}` | admin | skill e knowledge creati o importati, con il file; **`If-Match`**; le voci del catalogo spedito no |
| `GET /api/projects/{id}/blueprint/deletion` · `DELETE /api/projects/{id}/blueprint?confirm=<nome>` | admin | l'intero Blueprint, mai il codice; **`If-Match`** della disposizione |
| `DELETE /api/admin/costs/budgets/{provider}` | admin | **`If-Match`**; senza budget le run a consumo si fermano |
| `GET /api/tasks/{id}/deletion` · `DELETE /api/tasks/{id}?confirm=<titolo>` | admin | ADR-027: l'anteprima è un `DeletionPreview`, il `DELETE` risponde `204` (TD-72), **`If-Match`** |
| `GET /api/projects/{id}/deletion?tasks=` · `DELETE /api/projects/{id}?tasks=DETACH\|DELETE&confirm=<nome>` | admin | ADR-027: `DeletionPreview` e `204` come le altre eliminazioni (TD-72); la cartella del progetto resta sul disco |

I file si eliminano **solo** dentro cartelle che AI Company OS gestisce, e **a stadi**: rinominati e
nascosti, poi rimossi al commit o rimessi al loro posto al rollback (ADR-035 §5). Un file aperto da un
altro programma rifiuta l'eliminazione con `409` e il motivo.

### Knowledge Hub: app, marketplace, copie, aggiornamenti (PHASE 31, ADR-036)

Il Hub legge le skill delle app **solo** sotto le cartelle note (home dell'utente e `%APPDATA%`;
`aicos.hub.home`, `aicos.hub.app-data`) e scrive solo nelle cartelle personali (`~/.claude/skills`,
`~/.agents/skills`, `~/.gemini/antigravity/skills`, …). Ciò che sostituisce o toglie finisce in
`<aicos.home>/backups/skills/`, mai cancellato. Una sincronizzazione parte ogni
`aicos.hub.sync-interval` (default `PT5M`, `PT0S` la spegne).

Plugin e connettori del Marketplace si installano con le CLI delle app: `claude` (`~/.local/bin/claude.exe`, poi il
`PATH`) e `codex` (la più recente in `%LOCALAPPDATA%\OpenAI\Codex\bin`, poi il `PATH`); `aicos.hub.claude-cli` e
`aicos.hub.codex-cli` indicano un eseguibile preciso. `aicos.hub.windows` (vuoto: dal sistema) decide se un connettore
`npx` parte con `cmd /c`. Il file di Claude Desktop che il Hub modifica si salva prima in
`<aicos.home>/backups/app-config/`.

L'API di GitHub, anonima, concede 60 richieste l'ora: un token (`AICOS_GITHUB_TOKEN` in
`%USERPROFILE%\.aicos\local.env`, di sola lettura, nessuno scope per i repository pubblici; proprietà
`aicos.hub.github-token`) le porta a 5000. Va solo a `api.github.com` e non si scrive da nessuna parte (TD-79).

| Endpoint | Chi | Note |
|---|---|---|
| `GET /api/skill-hub/installed[?rescan=true]` | tutti | libreria + ogni app: app, cartelle, agenti che lavorano lì, skill con tipologia, categoria, plugin, stato delle copie, provenienza |
| `GET /api/skill-hub/installed/{id}` · `POST …/{id}/open` · `POST …/{id}/import {key?}` | operatore | contenuto (sola lettura), apri la cartella in VS Code, importa nella libreria (`201`) |
| `POST /api/skill-hub/sync` · `GET /api/skill-hub/events?limit=` | operatore | rilegge libreria e app; installate / rimosse / modificate dall'ultima volta |
| `GET /api/skill-hub/marketplaces` · `GET …/search?q=&provider=` · `GET …/{provider}/browse` | tutti | provider; ricerca su skills.sh, ClawHub e repository ufficiali (un provider giù non nasconde gli altri) |
| `GET /api/skill-hub/marketplaces/{provider}/package?ref=` | tutti | anteprima: file, `SKILL.md`, avvisi; niente viene scritto |
| `POST /api/skill-hub/install {provider, ref, key?, targets[]}` | operatore | nella libreria (`201`) e nelle app indicate; `409` se è già installata |
| `GET /api/skill-hub/library/{key}/copies` · `POST …/copies/{app} {replace}` | operatore | stato della copia per app; installa o aggiorna; `409 skill-hub-conflict` su una cartella non del Hub o modificata, `replace=true` sovrascrive con backup |
| `DELETE /api/skill-hub/library/{key}/copies/{app}` | admin | toglie una copia del Hub (resta come backup); una cartella non del Hub: `409` |
| `GET /api/skill-hub/library/{key}/package.zip` | tutti | la skill per Claude Desktop (*Impostazioni → Capacità → Skill*) |
| `GET …/marketplaces/search?q=&kind=SKILL\|PLUGIN\|CONNECTOR` · `GET …/marketplaces/{provider}/item?ref=` | tutti | plugin e connettori: scheda, valori richiesti, per ogni app il comando esatto (ADR-036 §6b) |
| `POST /api/skill-hub/plugins/install {provider, ref, target, confirmation?, values?}` | operatore | con la CLI dell'app; `NEEDS_CONFIRMATION` + sha256 se il marketplace dichiara un comando; `values` = le opzioni del plugin (`--config`, TD-88), mai conservate |
| `DELETE /api/skill-hub/installed/{id}` | admin | toglie un plugin o un connettore dall'app (CLI dell'app, o il file di configurazione con backup) (TD-90) |
| `POST /api/skill-hub/connectors/install {provider, ref, targets[], name?, values, replace?}` | operatore | un esito per app; i `values` (chiavi) vanno all'app e non si salvano né si restituiscono |
| `GET /api/skill-hub/updates` · `POST …/updates/check` · `POST …/updates/apply {ids[], overwrite}` | operatore | aggiornamenti noti; verifica online; applica uno per uno (`UPDATED`, `CONFLICT`, `FAILED`) |
| `PUT /api/skill-hub/library/{key}/source {provider, ref}` | operatore | collega una skill della libreria alla sua fonte online (TD-80): `inStep`, o l'ultima versione diventa un aggiornamento da confermare |
| `PUT /api/skill-hub/categories {name, category}` | operatore | categoria scelta a mano per nome (TD-76); `category` vuota torna all'euristica; `204` |

### Consumi: Antigravity, Kimi Code, Copilot (PHASE 33, ADR-038)

`GET /api/usage` ha tre fonti in più. **Antigravity** e **Antigravity IDE**: le quote di ogni modello che l'app ha
salvato nel suo stato (`%APPDATA%\Antigravity…\User\globalStorage\state.vscdb`, letto in sola lettura; proprietà
`aicos.usage.antigravity-home`, `aicos.usage.antigravity-ide-home`); si aggiornano quando l'app è aperta. **Kimi Code**:
aggiungi la tua chiave (console di Kimi Code → API Keys) al `local.env` e riavvia il backend:

```
AICOS_KIMI_CODE_API_KEY=<la tua chiave Kimi Code>
```

La chiave va solo a `https://api.kimi.com/coding/v1/usages` (`aicos.usage.kimi-code-base-url`), mai altrove; senza,
la scheda dice come aggiungerla. **GitHub Copilot**: nessun dato sul PC, solo il reset del primo del mese (00:00 UTC) e
la pagina ufficiale.

### Misure degli agenti (PHASE 35, ADR-041)

```bash
curl -s "http://127.0.0.1:8081/api/usage/measurements?from=2026-11-01&to=2026-11-30" -H "Authorization: Bearer $TOKEN"
```

Per le run a cui l'AI Engine ha risposto (le ultime 50, e raggruppate per modello e per agente) e per gli handoff (gli
ultimi 50): token in ingresso e in uscita (per Ollama `prompt_eval_count`, `eval_count`), le durate che il provider
riporta (totale, caricamento, lettura del prompt, generazione), la finestra di contesto chiesta (`num_ctx`, un
valore di configurazione), i caratteri del prompt di sistema e del messaggio; per un handoff i caratteri del pacchetto
e di ogni file che il pacchetto chiede di leggere (`null` se mancava). Senza date, il mese corrente. Solo valori
misurati: un valore che il provider non riporta è `null`, le medie sono sulle sole run che lo hanno, i caratteri non
diventano token. Nella console: **Consumi e quote → Misure degli agenti**. Le run e gli handoff precedenti a V42 non
hanno misure. Le durate arrivano solo da un engine aggiornato (campo `metrics` della risposta v1): con un engine
vecchio restano `null`.

### Skill nelle run e negli handoff (PHASE 35, ADR-041 §7–§8)

Una run dell'AI Engine riceve al più **due** skill o knowledge, quelle pertinenti alla task per parole chiave, e di
ciascuna solo la sezione `## Essenziale` (o il corpo fino al primo `##`), entro `aicos.runs.skill-essential-chars`
(default `1500`; per esempio `-Daicos.runs.skill-essential-chars=2500`). Un handoff a Claude Code, Codex, OpenCode,
Antigravity o Verdent nomina le skill invece di farle leggere: perché lo strumento le carichi, copiale prima nella sua
cartella dal **Knowledge Hub → Libreria → skill → Nelle app**; il pacchetto dice quali mancano.

### Prima della consegna e della run: la verifica (PHASE 36, ADR-042)

`GET /api/tasks/{id}/readiness?target=<target>&model=<modello>` (senza `target`: quello dell'agente; `engine` per una
run) elenca che cosa troverà l'agente, voce per voce, con stato `OK`, `WARNING` o `BLOCKING` e il motivo: task
(archiviata, completata, fase non approvata, nessun agente), strumento (si apre?), modello, contesto (`AGENTS.md`,
`CLAUDE.md`, `GEMINI.md`, documento della task e della fase), skill e knowledge (file in libreria, copia del Knowledge
Hub nella cartella dello strumento), MCP (scritto o da configurare a mano), tool, software. `POST /api/tasks/{id}/handoffs`
e `POST /api/tasks/{id}/runs` rifiutano ciò che blocca con `409 delivery-not-ready`, prima di scrivere o aprire.

Con il launcher spento (`aicos.launcher.enabled=false`) la consegna prepara comunque cartella, pacchetto e prompt (negli
appunti), registra il comando che avrebbe eseguito e risponde con `notOpened`: lo strumento lo apri tu.

Alla consegna i passaggi che AI Company OS aveva scritto in `AGENTS.md`, `.aicos/CONTEXT_MAP.md` e `tasks/*.md` di
un progetto iniziato prima, se sono ancora identici, si aggiornano al modo di consegnare di oggi; il file com'era resta
in `.aicos/upgrades/<data-ora>/`. Un passaggio cambiato a mano resta com'è.

### L'esito di una task in un file suo (PHASE 35, ADR-041 §10)

L'agente scrive l'esito completo in `tasks/TASK-NNN.esito.md` (`TASK.esito.md` per una task senza progetto) e nella
sezione *Esito* del documento della task un riassunto con il link. `GET /api/tasks/{id}/outcomes` legge prima il file,
poi la sezione: i documenti con l'esito dentro restano validi. Una run dell'AI Engine legge del documento della task le
sezioni di lavoro (obiettivo, scope, implementazione, contratti, file, test, criteri), non l'esito; implementazione, test
e criteri arrivano compattati, ciascuno entro `aicos.runs.task-section-chars` (default `800`).

### Come Ollama esegue ogni modello, e quale modello per quale task (PHASE 35, ADR-041 §11–§12)

Nella pagina **Modelli**, colonna *Esecuzione*: per ogni modello locale la finestra (`num_ctx`), quanto resta in memoria
(`keep_alive`) e la quantizzazione consigliata; «Modifica» li cambia (`PUT /api/catalog/models?key=…` con `numCtx`,
`keepAlive`, `quantization`, `If-Match`). Arrivano a Ollama con ogni richiesta dell'AI Engine (campi `context_window` e
`keep_alive` della richiesta v1); un engine vecchio li ignora. Cambiare la finestra fa ricaricare il modello.

Una task per cui nessuno ha scelto un modello (né la run né l'agente) va al modello del suo ruolo secondo
`backend/src/main/resources/catalog/model-routing.json`: compiti brevi (classificazione, riassunti, controlli) a
`qwen3.5:4b`, pianificazione e codice a `qwen3.5:9b`; la decisione del Master Orchestrator dice quale regola ha deciso.
Le run dei modelli locali girano una alla volta (`aicos.runs.local-concurrency`, default `1`) e aspettano in coda.

### Un ecosistema solo: gli agenti in OpenClaw, Open WebUI, LiteLLM (PHASE 37, ADR-043; ADR-045)

AI Company OS è dove gli agenti si creano; da **Agenti → Ecosistema** arrivano agli strumenti, quando lo chiedi.

| Rotta | Chi | Effetto |
|---|---|---|
| `GET /api/agent-sync` | chiunque abbia fatto l'accesso | per ogni agente attivo e ogni strumento: `IN_SYNC`, `BEHIND`, `NOT_PUBLISHED`, `NOT_APPLICABLE` (con il motivo), `MISSING`, `ADOPTED`, `UNAVAILABLE`; che cosa manca a ogni strumento; gli agenti che uno strumento ha già. Non scrive niente |
| `POST /api/agent-sync/publish {agentIds?, tools?}` | admin | pubblica o aggiorna; senza elenchi, tutti gli agenti attivi in tutti gli strumenti pronti. Un esito per agente e strumento |
| `POST /api/agent-sync/import {tool, externalIds?}` | admin | porta qui gli agenti che OpenClaw ha già: restano suoi, collegati |
| `DELETE /api/agent-sync/{tool}/agents/{id}` | admin | toglie dallo strumento ciò che è stato pubblicato; un agente portato da lì viene solo scollegato |
| `GET /api/agents/{id}/resource-suggestions` | chiunque | le skill e le knowledge della libreria adatte all'agente che ancora non ha |

Che cosa serve a ogni strumento:

- **OpenClaw**: la CLI `openclaw` sul `PATH`, una configurazione (`openclaw onboard`) e **il gateway acceso**
  (`openclaw daemon start`): con il gateway spento ogni comando di OpenClaw aspetta mezzo minuto, quindi il control
  plane gli chiede prima se c'è (`/healthz`, senza credenziali) e, se non c'è, lo dice. Indirizzo diverso da
  `http://127.0.0.1:18789`: `AICOS_OPENCLAW_GATEWAY_URL` (vuoto: nessun gateway, non viene chiesto). Il control plane
  usa i comandi di OpenClaw e non apre il suo file di configurazione. Cartella di stato diversa da `~/.openclaw`:
  `AICOS_OPENCLAW_STATE_DIR` (oppure `OPENCLAW_STATE_DIR`, che vale anche per la CLI).
- **Open WebUI**: una chiave API (in Open WebUI: Impostazioni → Account → Chiavi API; le chiavi vanno abilitate dal
  pannello di amministrazione) nel `local.env`, poi riavvia il backend:

  ```
  AICOS_OPENWEBUI_API_KEY=<la tua chiave di Open WebUI>
  ```

  Indirizzo diverso da `http://localhost:3000`: `AICOS_OPENWEBUI_URL`. La chiave va solo a quell'indirizzo.
- **LiteLLM**: il file di configurazione del gateway. Senza `AICOS_LITELLM_CONFIG` è quello di 3D Omniverse
  (`%USERPROFILE%\3D Omniverse\config\litellm_config.yaml`). Gli alias stanno in un blocco marcato in fondo a
  `model_list`; alla prima scrittura il file è copiato accanto a sé (`….aicos-backup-<data>`). Il gateway legge il file
  all'avvio: dopo una sincronizzazione, `docker restart litellm-gateway`.
- LM Studio non c'è più (ADR-045 §2): non è installato su questa macchina.

Una task si consegna a OpenClaw come a ogni altro strumento (target `openclaw`): si apre `openclaw tui` su una sessione
della task, con il prompt già inviato all'agente di OpenClaw che corrisponde al tuo.

### OpenClaw dentro la console (ADR-045)

La pagina **OpenClaw** (barra laterale, accanto a «Chat LLM»; anche in Integrazioni) mostra il gateway, gli agenti, una
conversazione con l'agente scelto e le sessioni recenti. La Control UI di OpenClaw non si incorpora: rifiuta di stare in
un'altra pagina (`X-Frame-Options: DENY`, non configurabile), e «Apri la Control UI» la fa aprire a
`openclaw dashboard` nel browser predefinito, già accoppiata.

| Rotta | Chi | Effetto |
|---|---|---|
| `GET /api/openclaw[?refresh=true]` | chiunque abbia fatto l'accesso | stato del gateway, agenti, sessioni dell'ultima lettura; una lettura nuova parte in background se quella è più vecchia di 30 s o se la chiedi |
| `POST /api/openclaw/messages {agentId, message}` | admin | `202`: il messaggio parte nella sessione `agent:<id>:aicos-console`; la risposta con `GET /api/openclaw/messages/{id}` |
| `GET /api/openclaw/messages` | chiunque | i messaggi inviati dalla console da quando il backend è acceso (al massimo 100) |
| `POST /api/openclaw/terminal {sessionKey}` | admin | apre `openclaw tui --session <chiave>` in Windows Terminal |
| `POST /api/openclaw/control-ui` | admin | `202`: `openclaw dashboard` apre la Control UI; l'esito è in `controlUi` della lettura |

**Lentezza**: ogni comando di OpenClaw su questa macchina impiega 12–60 s anche con il gateway acceso; la pagina mostra
l'ultima lettura con l'ora e dice quando ne sta facendo una. Una risposta di un agente arriva dopo quel tempo più il suo.

### Nessuna pagina aspetta (ADR-046)

- Appena il backend è pronto legge in background il catalogo dei programmi e gli agenti e le sessioni di OpenClaw
  (log: `Warm-up: catalog detected in … ms`). Solo letture; `aicos.warm-up=false` lo spegne.
- Agenti → Ecosistema mostra subito la matrice: OpenClaw risponde con l'ultima lettura (tenuta 30 s, poi rinnovata
  dietro) e, finché non è mai stato letto, le sue celle dicono «lettura…» e la pagina chiede di nuovo ogni 3 s. La stessa
  lettura serve la pagina OpenClaw. Pubblicare o portare qui rilegge prima se la lettura ha più di 60 s.
- Il Software Hub tiene l'elenco del menu Start 10 minuti (rinnovato in background), le risposte dei servizi e dove
  stanno i programmi 60 s; «Aggiorna» guarda di nuovo tutto.
- Open WebUI in Chat LLM, e le altre app incorporate, restano caricate dopo la prima apertura; «Ricarica» le ricarica.

### Il diario degli agenti e le modifiche al codice (ADR-047)

- Ogni consegna crea `TASK-NNN.diario.md` accanto al documento della task (`TASK.diario.md` nell'inbox) e chiede
  all'agente una riga per passo, con l'ora del sistema: `- 2026-11-13T12:04:05+01:00 · Letto tasks/TASK-017.md`.
- Prima di aprire lo strumento, la consegna copia i file di testo della cartella in `<aicos.home>/snapshots/task-<id>/`
  (proprietà `aicos.snapshots.root`); le modifiche sono la cartella contro quella copia. Una copia per task: l'ultima.
- `GET /api/journal?agentId=&limit=` (consegne, avvii, esecuzioni, passi del diario, esito, review),
  `GET /api/tasks/{id}/changes` e `GET /api/tasks/{id}/changes/file?path=` (il file riga per riga).
- Nell'Ufficio 3D: «Diario» e «Modifiche al codice» nel pannello dell'agente, l'ultima voce sul cartellino, il «Diario
  dell'ufficio» in fondo. Una task consegnata prima di questa versione non ha copia: le modifiche riga per riga arrivano
  dalla consegna successiva.
- «Accetta e completa» e «Completa», finché l'agente non ha scritto l'esito, non sono l'azione principale e chiedono
  conferma.

### Imparare facendo: lezioni, esercizi, ripasso (PHASE 37, ADR-044)

Alla consegna di una task scegli **come lavorarci**: «Imparo» (l'agente scrive la lezione, i file li tocchi tu), «Non
posso seguire ora» (l'agente lavora da solo e lascia la lezione di ripasso), «Solo il lavoro». Sull'API è il campo
`learning` (`TEACH`, `RECAP`, `NONE`) di `POST /api/tasks/{id}/handoffs`; senza, decide il livello del progetto.

La lezione è un file del progetto, `lessons/<TASK>.lezione.md`, nel formato che il pacchetto di consegna dà all'agente.
La pagina **Impara** la fa vivere:

| Rotta | Effetto |
|---|---|
| `GET /api/learning` | le lezioni di tutti i progetti, le carte dovute oggi, i giorni di fila |
| `GET /api/projects/{id}/lessons` · `…/lessons/view?path=` | l'elenco; una lezione, senza le risposte di ciò che non hai ancora fatto |
| `POST …/lessons/prediction {path, answer}` | la tua previsione; la risposta attesa arriva qui |
| `POST …/lessons/step {path, step, manual?}` | controlla che il codice del passo sia nel file indicato, nella cartella del progetto |
| `POST …/lessons/exercise {path, exercise, answer?, reveal?}` | controlla la risposta; `reveal` mostra la soluzione |
| `GET /api/learning/review` · `GET|POST /api/learning/review/{id}` | le carte da ripassare; il retro di una carta; «lo sapevo» o no |

### File dei progetti (PHASE 33, ADR-039)

Il bottone **File** nella barra in alto apre a sinistra l'albero della cartella di un progetto; un file si apre al posto
della pagina (*Chiudi* o `Esc` per tornare). Sola lettura.

| Endpoint | Chi | Note |
|---|---|---|
| `GET /api/projects/{id}/browse[?path=]` | tutti | una cartella, cartelle prima; al più 5000 voci (`truncated`) |
| `GET /api/projects/{id}/browse/file?path=` | tutti | `TEXT` con il contenuto (UTF-8, fino a 2 MB), oppure `IMAGE`, `BINARY`, `WITHHELD` (file di credenziali, mai letti), `TOO_LARGE` |
| `GET /api/projects/{id}/browse/image?path=` | tutti | i byte di un'immagine (fino a 10 MB); ogni altro file `400` |

Fuori dalla cartella (`..`, percorsi assoluti, link verso l'esterno): `400 workspace-path-refused`.

### «Apri con» e menu contestuale dei file (PHASE 33, ADR-040)

Nel visualizzatore, **Apri con ‹programma›** apre il file con il programma del Software Hub che il tipo di file
suggerisce; la freccia accanto li elenca tutti. Nell'albero, il tasto destro (o il tasto menu, o Maiusc+F10) apre il
menu: Apri, Apri con, Mostra in Esplora risorse, Copia percorso, Rinomina (`F2`), Nuovo file, Nuova cartella, Sposta nel
Cestino (`Canc`).

| Endpoint | Chi | Note |
|---|---|---|
| `POST /api/software/{key}/launch` `{projectId, path}` | tutti | apre il file con la voce del catalogo, dove `fileArgs` mette `{file}`; solo un `.exe`, solo dentro la cartella |
| `POST /api/projects/{id}/browse/rename` `{path, name}` | tutti | nella stessa cartella; mai sopra un nome (`409 workspace-entry-exists`) |
| `POST /api/projects/{id}/browse/create` `{parent, name, kind}` | tutti | `FILE` o `DIRECTORY` vuoti, `201` |
| `GET /api/projects/{id}/browse/deletion?path=` | tutti | `DeletionPreview` dello spostamento nel Cestino |
| `DELETE /api/projects/{id}/browse?path=` | tutti | nel **Cestino di Windows**, `204`; mai eliminato per sempre |
| `POST /api/projects/{id}/browse/reveal` `{path}` | tutti | Esplora risorse con l'elemento selezionato |

Non si rinominano né si tolgono la struttura del workspace, `.git`, i collegamenti e i documenti a cui punta una task,
una fase o un handoff (`409 workspace-entry-in-use` / `409 deletion-blocked`); un progetto archiviato si legge e basta.
Il catalogo dice come ogni programma apre un file (`fileArgs`) e per quali file è la scelta giusta (`fileTypes`): V41
li imposta per VS Code, Antigravity IDE, IntelliJ, PyCharm, WebStorm, Visual Studio, NetBeans, Notepad++, Blender e
MySQL Workbench.

### Errori

Ogni risposta d'errore è un `ProblemDetail` (RFC 9457) con un `type` **stabile**
`urn:ai-company-os:problem:<slug>` — ADR-007. **Il `type` è il contratto; il `title` è prosa** e
può essere riscritto: un client deve ramificare sul primo.

```json
{
  "type": "urn:ai-company-os:problem:validation-failed",
  "title": "Invalid request payload",
  "status": 400,
  "detail": "The request body failed validation",
  "errors": { "status": "status must be one of OPEN, IN_PROGRESS, DONE" }
}
```

Un body invalido (per esempio `{}`) è rifiutato con `400` e **nulla viene scritto** sul database.

## 2b. Avviare l'AI Engine (PHASE 5, ADR-015)

Il servizio Python di ADR-001: riceve un prompt, restituisce un completamento. Senza stato, senza
database. Prerequisito: Python ≥ 3.11.

```bash
cd ai-engine
python -m venv .venv
.venv/Scripts/python -m pip install -r requirements-dev.txt   # su Linux/macOS: .venv/bin/python
.venv/Scripts/python -m app
```

Ascolta su **`127.0.0.1:8090`**. Profilo `dev` per default, con token fra servizi
`dev-engine-token-change-me`; fuori da `dev` `AICOS_ENGINE_TOKEN` è obbligatoria.

| Rotta | Auth | |
|---|---|---|
| `GET /health` | no | `{"status":"UP"}` |
| `GET /v1/models` | `Bearer` | modelli e disponibilità |
| `POST /v1/completions` | `Bearer` | `{model?, system?, messages[], max_tokens?}` |

```bash
curl -s -X POST http://127.0.0.1:8090/v1/completions \
  -H "Authorization: Bearer dev-engine-token-change-me" -H "Content-Type: application/json" \
  -d '{"model":"ollama:qwen3.5:4b","messages":[{"role":"user","content":"Ciao"}]}'
```

| Provider | Id | Costo | Come si abilita |
|---|---|---|---|
| `echo` | `echo:default` (default) | zero | sempre attivo; **deterministico, non è un modello** |
| `ollama` | `ollama:<nome>` | zero, locale | Ollama in esecuzione su `AICOS_ENGINE_OLLAMA_URL` (default `http://127.0.0.1:11434`) e un modello scaricato (`ollama pull qwen3.5:4b`) |
| `anthropic` | `anthropic:<modello>` | **a consumo** | **solo** impostando `ANTHROPIC_API_KEY`. Spento per default; dal 2026-09-25 nessun modello API nel catalogo (l'operatore usa Claude via abbonamento) |

Altre variabili: `AICOS_ENGINE_DEFAULT_MODEL`, `AICOS_ENGINE_ANTHROPIC_MODELS` (lista separata da
virgole), `AICOS_ENGINE_HOST`, `AICOS_ENGINE_PORT`, `AICOS_ENGINE_PROFILE`.

Modelli locali (PHASE 29, ADR-034):

| Variabile | Default | Effetto |
|---|---|---|
| `AICOS_ENGINE_OLLAMA_NUM_CTX` | `16384` | finestra di contesto chiesta a Ollama. Senza GPU Ollama userebbe 4096 token: un modello che ragiona (le run testuali lasciano il *thinking* attivo) riempiva la finestra col ragionamento e chiudeva con `finish_reason: length` e risposta vuota. `0` lascia il default di Ollama |
| `AICOS_ENGINE_OLLAMA_NUM_CTX_BY_MODEL` | `deepseek-coder-v2:16b=4096,llama3.2:3b=4096` | finestra più piccola per i modelli con una cache di contesto pesante: a 16K DeepSeek passa da 9,4 a 12,6 GB e Llama 3.2 da 2,4 a 3,7, contro +0,15–0,4 GB di Qwen 3.5, Gemma 4 e LFM2.5 |
| `AICOS_ENGINE_OLLAMA_NUM_GPU_BY_MODEL` | `lfm2.5:8b=0` | quanti layer di un modello vanno sulla GPU (`num_gpu` di Ollama); un modello non elencato è lasciato a Ollama. Ollama accende l'iGPU per tutti i modelli insieme (`OLLAMA_IGPU_ENABLE=1`, **accesa su questo PC dal 2026-10-10**): misurato sull'Arc 140V, Qwen 3.5 e Gemma 4 elaborano il prompt 2–3,7× più in fretta, LFM2.5 genera a metà velocità — per questo resta sulla CPU (TD-67) |
| `AICOS_ENGINE_OLLAMA_MODELS_DIR` | `OLLAMA_MODELS`, altrimenti `~/.ollama/models` | dove Ollama tiene i modelli scaricati. Se Ollama è acceso (`/api/version` risponde) ma il suo elenco `/api/tags` non arriva entro 3 s, l'engine dà come disponibili i modelli dell'ultimo elenco, o quelli di questa cartella, e lo dice nel dettaglio di ciascuno; solo un Ollama che non risponde a niente è «non raggiungibile» (PHASE 36, ADR-042 §6.3) |
| `AICOS_ENGINE_OLLAMA_THINK` | `false` | se una risposta testuale «ragiona» prima di rispondere. Misurato su questa CPU: con il ragionamento acceso Qwen 3.5 consumava 4–6 mila token (10–20 minuti) senza arrivare alla risposta, spento rispondeva giusto in ~740 token. `true` lo riaccende, `model` lo lascia al modello. Le risposte JSON non ragionano mai |
| `AICOS_ENGINE_OLLAMA_FALLBACKS` | `lfm2.5:8b=qwen3.5:4b,gemma4:e4b=gemma4:e4b-legacy,qwen3.5:9b=qwen3.5:4b` | se Ollama non ha un modello (404) risponde il successivo della catena; la risposta dice quale modello ha davvero lavorato (`model`). Vuota = nessun ripiego |

Configurazione dei modelli per agente, misure e rollback: [ADR-034](adr/ADR-034-local-model-upgrade.md);
`scripts\rollback-local-models.ps1` (prova a secco di default).

Test dell'engine: `cd ai-engine && .venv/Scripts/python -m pytest` (nessuna rete, nessun costo).

## 2c. Avviare la console (PHASE 7, ADR-017)

Prerequisito: Node ≥ 22.

```bash
cd frontend
npm ci
npm run dev        # http://localhost:5173
```

Deve girare su `http://localhost:5173`: è l'origine che il profilo `dev` del backend ammette
(`aicos.cors.allowed-origins`). Accedi con utente e password: il control plane proposto è sullo stesso host
da cui apri la console (`http://localhost:8081` se apri `http://localhost:5173`), perché il cookie di sessione
torna solo allo stesso nome host.

| Comando | |
|---|---|
| `npm test` | 177 test (Vitest, `fetch` finto: nessun backend necessario; timeout di 15 s per test, `vite.config.ts`) |
| `npm run typecheck` / `npm run build` | controllo dei tipi / build di produzione in `dist/` |
| `npm run api:types` | rigenera `src/api/schema.d.ts` da `docs/api/openapi.json` |

Il contratto: `docs/api/openapi.json`, prodotto dal codice e tenuto identico da
`OpenApiContractTest`. Dopo una modifica voluta dell'API:
`cd backend && ./mvnw test -Dtest=OpenApiContractTest -Dopenapi.write=true`, poi
`cd frontend && npm run api:types`. La CI fallisce se uno dei due è indietro.

## 3. Eseguire i test

```bash
cd backend
./mvnw test
```

I test girano contro un **PostgreSQL reale** avviato da Testcontainers, non su database embedded. **Docker deve essere in esecuzione**, altrimenti i test falliscono all'avvio del container.

### La stessa suite in CI

`.github/workflows/ci.yml` esegue **esattamente questo comando** — `./mvnw -B clean test` in
`backend/` — su `ubuntu-latest` con JDK 21 (Temurin), a ogni push e a ogni pull request, e a
richiesta con *Run workflow*.

**Non c'è un blocco `services: postgres`, ed è deliberato.** È la cosa ovvia da aggiungere a un
workflow per un progetto i cui test usano PostgreSQL, e qui sarebbe sbagliata: nessuno si
collegherebbe a quel servizio. La suite non prende il database dall'ambiente, se lo **avvia da
sé** con Testcontainers. Quello che serve davvero è un **daemon Docker**, che i runner
`ubuntu-latest` hanno, e un passo del workflow lo verifica esplicitamente perché la sua assenza
altrimenti fallirebbe dentro Testcontainers con un messaggio che non nomina la causa.

I report di Surefire sono caricati come artefatto **anche quando il job fallisce** — soprattutto
allora, perché sono l'unico modo di vedere quale test è rosso senza rieseguire il job.

> ✅ **Attiva dal 2026-09-23.** Prima run verde: `35863517006` — 9 step su 9 `success` su
> `ubuntu-latest` in 1m26s, `./mvnw -B clean test` compreso. **TD-14 chiuso**:
> `tasks/TASK-012/EVIDENCE_TD14.md` §11.

## 4. Profili

| Profilo | Uso | Sorgente della configurazione |
|---|---|---|
| `dev` (default) | sviluppo locale | `application-dev.properties`, default sovrascrivibili da variabili d'ambiente |
| `test` | test automatici | datasource fornito da Testcontainers; solo lo stream di schema, nessun seed |
| `prod` | produzione | **solo** variabili d'ambiente (`POSTGRES_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD`); nessun default, solo lo stream di schema |

Avvio con profilo esplicito:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod
```

## 5. Schema del database

Lo schema è di proprietà di Flyway, non di Hibernate. Schema e seed sono **due stream
Flyway indipendenti**, con tabelle di storia distinte (ADR-003):

| Stream | Cartella | Tabella di storia | Applicato da |
|---|---|---|---|
| Schema | `backend/src/main/resources/db/migration` | `flyway_schema_history` | tutti i profili |
| Seed di sviluppo | `backend/src/main/resources/db/dev` | `flyway_dev_seed_history` | solo il profilo `dev` |

Perché separati: finché il seed viveva nello stream dello schema come `V1000`, il database
dev era alla versione 1000 e una successiva `V2` non era più applicabile
(`Detected resolved migration not applied to database: 2`). Con due stream lo schema resta
lineare — `V1`, `V2`, `V3`, … — sia che il database sia stato seminato sia che non lo sia.

### Due numeri diversi: lo stream e il tuo database

Non vanno confusi, ed è un equivoco che è già costato una diagnosi sbagliata:

| | Che cos'è | Come si legge |
|---|---|---|
| **Migration stream** | La migrazione più alta che **esiste nel repository**. Proprietà del codice | `ls backend/src/main/resources/db/migration` |
| **Versione del tuo database** | Ciò che è stato realmente **applicato** a quell'installazione. Proprietà del volume | `docker exec aicompany-postgres psql -U aicompany -d aicompany -c "SELECT version, script FROM flyway_schema_history WHERE success ORDER BY installed_rank;"` |

Al 2026-09-19: lo **stream è a `V8`**; il **database di sviluppo locale è a `V3`** e non ha mai
visto `V4`…`V8`. Non è un difetto — quel database non viene avviato da un po'. Al primo avvio in
profilo `dev` le cinque migrazioni si applicheranno in ordine. **Verificato su un clone di quel
database**: `V7` passa perché l'unica riga di `tasks` ha `status = 'OPEN'`, e `V8` converte i tre
agenti da `active = TRUE` a `status = 'ACTIVE'` senza perdere righe. **Non serve
`docker compose down -v`.**

Quando un documento dice «schema a `V8`» **senza qualificatore, intende lo stream**, mai un
database.

**La prossima migrazione di schema prende il numero successivo alla testa dello stream, e va in
`db/migration`.** Al 2026-09-23 la testa è **`V11`**, quindi la prossima è `V12__....sql` — ma va
letta col comando qui sotto, non da questa riga. I numeri del seed
sono indipendenti e non vanno considerati.

Per leggere la testa invece di fidarsi di questo paragrafo:

```bash
ls backend/src/main/resources/db/migration
```

> Questa riga diceva «la prossima si chiama `V2__...sql`» fino a TASK-011, quando lo stream era
> già a `V7`. Non era documentazione incompleta: **istruiva a sbagliare**, perché una `V2` nuova
> viene rifiutata da Flyway. Da qui il comando qui sopra.

Le migrazioni applicate finora:

| Versione | Che cosa introduce |
|---|---|
| `V1` | `agents`, `tasks` |
| `V2` | `projects`, con `projects_status_check` e unicità del nome |
| `V3` | `tasks.project_id` + FK + indice |
| `V4` | `agents.created_at`/`updated_at`, unicità del nome case-insensitive |
| `V5` | `version` su tutte e tre le tabelle (ADR-009) |
| `V6` | `tasks.agent_id` + FK + indice |
| `V7` | `tasks_status_check`: vocabolario chiuso di `Task.status` (ADR-011) |
| `V8` | `agents.status` + `agents_status_check`, e **`agents.active` eliminata** (ADR-012). **La prima migrazione distruttiva dello stream**: un database che la esegue non torna a `V7` eseguendo SQL al contrario |
| `V9` | `tasks_priority_check`: vocabolario chiuso di `Task.priority` (TASK-016). Si ferma, senza toccare la riga, su un valore fuori vocabolario |
| `V10` | `task_runs` (ADR-016): stato, prompt, esito, con vincoli che legano l'esito allo stato e al più una run non finita per task |
| `V11` | `agents.model`, nullable (TASK-020) |

Hibernate gira in `validate`: se le entità e le migrazioni divergono, **l'avvio fallisce** con `Schema validation: missing column ...`. È il comportamento voluto — la correzione è una nuova migrazione, mai una modifica automatica dello schema.

Limite da conoscere: `validate` verifica presenza e compatibilità di tipo delle colonne
mappate, **non** ogni proprietà dello schema. La rimozione manuale di un `NOT NULL` non fa
fallire l'avvio; una colonna mancante sì. I vincoli sono coperti dai test SQL.

### Database dev creato prima di TASK-001A

Un database dev che contiene ancora `V1000__dev_seed_agents.sql` in `flyway_schema_history`
si aggiorna **da solo al primo avvio in profilo `dev`**: la riga legacy viene rimossa e il
seed viene registrato nel proprio stream. Nel log compare

```
Removed the legacy V1000__dev_seed_agents.sql entry from flyway_schema_history
```

Nessun dato viene cancellato e **non serve `docker compose down -v`**. Il seed non viene
duplicato: lo script ha un `WHERE NOT EXISTS` sul nome dell'agent. Verifica manuale:

```bash
docker exec aicompany-postgres psql -U aicompany -d aicompany -c "SELECT version, script FROM flyway_schema_history ORDER BY installed_rank;"
```

Dopo la transizione **non deve contenere alcuna riga `1000`**: solo le versioni di schema
applicate, in ordine, a partire da `1 | V1__create_agents_and_tasks.sql`.

> Fino a TASK-011 questa riga diceva «deve contenere **solo** `1 | V1__...`», vero appena dopo
> TASK-001A e falso da `V2` in poi. Ciò che la verifica deve cercare è l'**assenza** della riga
> legacy, non la presenza di una sola riga.

Per ripartire da un database pulito:

```bash
docker compose down -v && docker compose up -d
```

⚠️ `-v` cancella il volume e tutti i dati locali.

## 6. Avvertenze

- **Non promuovere un database di sviluppo a produzione.** È una **policy operativa, non un controllo tecnico**: il profilo `prod` legge solo `flyway_schema_history` e ignora del tutto lo stream del seed, quindi si avvia senza errori sia su un database mai seminato sia su uno seminato in dev. Nulla impedisce a `prod` di puntare a un database di sviluppo — la separazione evita che i due stream interferiscano, non protegge da una configurazione sbagliata.
- **Un solo profilo operativo per avvio.** Combinazioni come `dev,prod` non sono un confine di sicurezza: attivano il bean del seed.
- **L'autenticazione esiste da TASK-013, ma è un token per operatore, non un sistema di utenti**:
  non esporre backend o database fuori da `localhost` senza TLS davanti. Un bearer token in chiaro
  su una rete è una password in chiaro.
- Il seed di sviluppo è **dato dimostrativo**, non dato di riferimento di produzione.
