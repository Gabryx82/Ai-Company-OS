# ADR-049 — Un database per due sistemi: il passaggio di consegne tra Windows e Linux

- **Stato**: Implementata, in attesa della review umana; committata sul branch `autonomous/phase-39-db-handoff`, non
  mergiata né pushata
- **Data**: 2026-12-15 (iniziata il 2026-12-09)
- **Decisa da**: agente, su direttiva dell'operatore del 2026-12-09: «Unisci il branch phase-38 e pubblicalo, poi
  windows e omarchy devono essere sincronizzati, le modifiche ai progetti che faccio su omarchy li devo ritrovare in
  windows». Delle due strade proposte (un database solo, raggiungibile da entrambi, oppure il passaggio di consegne sul
  disco di Windows) l'operatore ha scelto «Passaggio di consegne».
- **Estende**: ADR-048 (il control plane su Linux). Non ne rivede nessuna.

## 1. Il problema

Sullo stesso PC ci sono Windows e Omarchy (Linux), in dual boot. Il codice e i progetti sono già comuni: Linux lavora
sul posto nelle cartelle di Windows (`/mnt/windows/Users/gabry/AI-Company-OS` e `…/AI-Company-Projects`), quindi i file
di un progetto sono gli stessi da entrambe le parti. Il database no: ognuno dei due sistemi ha il suo PostgreSQL in
Docker. Quello di Windows sta nel disco virtuale WSL di Docker Desktop, che Linux non legge senza estrarlo. Un progetto
creato o una task chiusa su Linux non comparivano su Windows, e viceversa.

## 2. Decisione

I due sistemi non sono mai accesi insieme, quindi il database ha **un proprietario alla volta**. Il sistema che si
ferma consegna una copia del suo database; il sistema che parte la prende, se è più recente della sua, prima che il
control plane apra il database.

La consegna sta nella cartella `.aicos` di Windows, l'unica che entrambi leggono e scrivono:
`C:\Users\<utente>\.aicos\handoff` su Windows, `/mnt/windows/Users/<utente>/.aicos/handoff` su Linux. Linux usa ora
quella stessa `.aicos` come `AICOS_HOME`, al posto di `~/.aicos`, quindi anche segreti, libreria e istantanee sono una
cosa sola.

Le strade scartate:

| Strada | Perché no |
|---|---|
| Un PostgreSQL solo, in rete o nel cloud | serve un server sempre acceso e raggiungibile da entrambi; l'operatore ha scelto il passaggio di consegne |
| La cartella dati di PostgreSQL sul disco NTFS, usata da entrambi i container | PostgreSQL su ntfs-3g (FUSE) da un lato e sui bind mount di Docker Desktop dall'altro: permessi e `fsync` non garantiti, e i due container devono avere lo stesso formato su disco. Un errore lì rovina il database |
| Replica logica tra i due PostgreSQL | richiede che siano accesi insieme, cosa che in dual boot non accade mai |

## 3. Gli script

| File | Dove gira | Che cosa fa |
|---|---|---|
| `scripts/db-handoff.sh` | Linux (bash) | prende e consegna; decide; tiene i file |
| `scripts/db-handoff.ps1` | Windows (PowerShell 5.1 o 7) | lo stesso, riga per riga, per Windows |
| `scripts/db-handoff-pg.sh` | **dentro il container PostgreSQL** (sh di Alpine) | dump, impronta, ripristino, cartelle, scambio |

Il lavoro sui dati lo fa `db-handoff-pg.sh` dentro il container, che i due script vi copiano a ogni chiamata. Così il
dump e la sua impronta escono dagli stessi comandi, con gli stessi strumenti, su entrambi i sistemi, e lo script di
Windows non deve trattare testo. Lo script lo riceve sempre con fine riga LF, anche da un checkout di Windows con
`core.autocrlf=true`. In più `.gitattributes` fissa `*.sh` a LF.

Comandi, uguali nei due script: `in`, `out`, `watch`, `status`, `use-shared`, `keep-local`. Escono con 0 (fatto, o
niente da fare), 3 (conflitto, niente è cambiato), 1 (errore).

## 4. I file della consegna

| File | Contenuto |
|---|---|
| `aicompany.sql` | il dump in SQL (`pg_dump --no-owner --no-privileges`), senza i dati di `auth_sessions` e senza le righe `\restrict` |
| `aicompany.meta` | `generation`, `writer` (`windows` o `linux`), `written_at`, `root`, `sha256` del dump, `fingerprint` |
| `state-<sistema>.meta` | la `generation` e la `fingerprint` dell'ultimo scambio di quel sistema |
| `conflict-<sistema>-<impronta>.sql` | il database di un sistema che non ha potuto consegnare per un conflitto (uno per stato, non uno per tentativo) |
| `replaced-<generazione>-<sistema>.sql` | una consegna sostituita da `keep-local` |
| `.lock` | una cartella: un solo passaggio alla volta; uno lasciato da un sistema spento a metà scade dopo 15 minuti |
| `watch-windows.log` | il log del processo nascosto di Windows |

I file `.meta` sono righe `chiave=valore` in UTF-8 senza BOM, con fine riga LF, come li scrive Linux. Ogni file è
scritto accanto a quello vero e poi rinominato al suo posto. Il dump è controllato con il suo `sha256` dopo la copia,
prima di sostituire la consegna; chi lo prende lo ricontrolla prima di importarlo.

## 5. Che cosa conta come modifica: l'impronta

Consegnare un database identico a quello preso, o vedere un conflitto dove l'operatore non ha cambiato nulla, sarebbe
rumore. L'impronta è lo `sha256` del dump senza:

- i commenti (data e ora del dump);
- le righe di `security_events`, `skill_snapshot` e `skill_sync_events` e le loro sequenze. Sono gli accessi, e la
  scansione delle skill, che ogni sistema rifà sulle sue cartelle ogni pochi minuti;
- di `app_users`, le colonne di servizio del login: `last_login_at`, `failed_attempts`, `locked_until`, `version`,
  `updated_at`.

Un accesso alla console e la scansione delle skill non sono quindi modifiche. Un nome, una password, una task, un
progetto sì. Queste tabelle viaggiano comunque nel dump, quando c'è altro da consegnare. Verificato sul database vero:
con il sistema acceso e nessuno al lavoro l'impronta non cambia.

## 6. Le regole

**`in`** (prima del control plane):

1. Se la consegna non è più recente dell'ultimo scambio di questo sistema, non fa nulla.
2. Se questo database è cambiato dall'ultimo scambio e la consegna è più recente: **conflitto**. Esce con 3 e non
   tocca nulla.
3. Altrimenti ripristina il dump in un database nuovo (`<db>_handoff`, in una sola transazione), sposta le cartelle
   dei progetti (§7) e scambia i nomi. Il database di prima resta come `<db>_prev_<ora>`; se ne tengono tre.

Si rifiuta di procedere se il database è in uso (control plane acceso) o se il dump non corrisponde al suo `sha256`.

La prima volta su un sistema, cioè senza `state-<sistema>.meta`, prende la consegna e tiene il suo database come copia.

**`out`**:

1. Se l'impronta è quella dell'ultimo scambio, non fa nulla.
2. Se intanto l'altro sistema ha consegnato qualcosa che questo non ha preso: **conflitto**. Il dump di questo
   sistema resta a parte, la consegna dell'altro non si tocca.
3. Altrimenti consegna con `generation` = la più alta delle due + 1.

**Conflitto**: si tiene uno dei due database interi, a control plane fermo:

- `use-shared` prende la consegna; questo database resta come copia;
- `keep-local` consegna questo database; quello dell'altro resta come file `replaced-…`.

Le due versioni non si fondono riga per riga: chi sceglie è l'operatore, e niente si perde.

Un conflitto nasce solo se un sistema si ferma senza consegnare, dopo una modifica, e poi l'altro modifica e consegna.

## 7. Le cartelle dei progetti

`projects.workspace_path` è l'unico percorso che il control plane usa per aprire una cartella. Ogni consegna dice la
sua radice: la cartella che contiene `AICOS_HOME`, cioè `C:\Users\gabry` su Windows e `/mnt/windows/Users/gabry` su
Linux (`AICOS_HANDOFF_ROOT` può dirne un'altra). Chi prende la consegna sposta sotto la propria radice i percorsi che
stanno sotto quella dell'altro, cambiando anche i separatori. Una radice di Windows si confronta senza distinguere
maiuscole e minuscole, come fa Windows. I percorsi fuori dalla radice non si toccano (TD-105).

## 8. Quando si passa

| | Windows | Linux |
|---|---|---|
| all'avvio | `start-dev.ps1`: `in` dopo PostgreSQL, prima dell'AI Engine e del control plane | `aicos start`: lo stesso |
| mentre gira | un processo nascosto (`watch`): `out` ogni minuto e una volta ancora quando il control plane si ferma | `aicos` avvia `watch` allo stesso modo |
| all'arresto | `stop-dev.ps1` (nuovo): ferma console, control plane ed engine e fa `out` | `aicos stop`; allo spegnimento un'unità systemd fa `out` prima che Docker e il disco di Windows si fermino |

Se `in` dà un conflitto o un errore, l'avvio continua con il database del sistema, come prima, e lo dice. Con un
database diverso da `aicompany` (`-Database`) o con `-NoHandoff` il passaggio non c'è.

`aicos` e l'unità systemd stanno fuori dal repository, sulla macchina Linux (ADR-048): `docs/RUNNING.md` §0c dice come
collegarli.

## 9. Compatibilità

- **PostgreSQL**: le righe `\restrict` che `pg_dump` 17.6+ scrive cambiano a ogni dump e un `psql` più vecchio le
  rifiuta. I due Docker possono avere immagini `postgres:17-alpine` diverse (TD-94), quindi le righe si tolgono.
- **Migrazioni**: il codice è uno solo (la cartella condivisa), quindi le migrazioni sono le stesse. Un database
  consegnato prima di una migrazione nuova è migrato da Flyway all'avvio, come sempre.
- **Sessioni**: `auth_sessions` non viaggia. Dopo il cambio di sistema si accede di nuovo.
- **Windows PowerShell 5.1**: lo stderr dei comandi nativi è giudicato dal codice d'uscita, non da
  `ErrorActionPreference`. Nessun argomento vuoto, perché 5.1 li scarta: una radice assente si passa come `-`. Nessun
  BOM nei file scritti.

## 10. Che cosa cambia su Windows

- `start-dev.ps1` fa `in` e lascia il processo nascosto. Finché Linux non ha consegnato nulla, `in` dice «no handoff
  yet» e prosegue; il primo `out` di Windows crea la consegna.
- Nasce `C:\Users\<utente>\.aicos\handoff`, e dentro Docker il database `aicompany` può essere sostituito da quello
  preso, con la copia di prima conservata (`aicompany_prev_…`).
- Niente altro: con `-NoHandoff` lo script fa esattamente ciò che faceva.

## 11. Debiti

- **TD-104** — La scansione delle skill (`SkillSync`, ADR-036) registra lo stato delle cartelle della macchina su cui
  gira, ma vive nel database condiviso. A ogni cambio di sistema trova le cartelle dell'altro e scrive nel registro
  della sincronizzazione skill «aggiunte» e «tolte» che nessuno ha fatto. Non conta come modifica (§5), ma il registro
  le mostra.
- **TD-105** — Si sposta solo `projects.workspace_path`. Restano nella forma dell'altro sistema:
  - i percorsi nello storico (comandi dei passaggi di consegne, file letti, eventi di sicurezza, configurazione del
    software, sorgenti delle skill installate);
  - le cartelle dei progetti fuori dalla cartella dell'utente.

  Lo storico non apre cartelle; un progetto fuori dalla radice va spostato a mano dalla console.

## 12. Verifica

Vedi la sezione PHASE 39 di `.company-os/PROJECT_STATE.md`: i due collaudi (`scripts/db-handoff-test.sh`,
`scripts/db-handoff-test.ps1`) e la prima consegna vera.
