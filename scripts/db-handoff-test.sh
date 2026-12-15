#!/usr/bin/env bash
# Tests scripts/db-handoff.sh (PHASE 39, ADR-049) on throwaway databases: two copies of the real one,
# ht_linux and ht_windows, play the two systems of the dual boot in the same PostgreSQL container.
# The real database is only read (pg_dump); every ht_* database and the temporary folder are removed
# at the end. Needs the aicompany-postgres container running.
#
#   scripts/db-handoff-test.sh
set -uo pipefail
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
H="$HERE/db-handoff.sh"
PG=${AICOS_POSTGRES_CONTAINER:-aicompany-postgres}
SOURCE=${POSTGRES_DB:-aicompany}
T=$(mktemp -d)
LROOT=/srv/aicos-test/gabry
WROOT='C:\Users\aicos-test'
fail=0

ok()  { printf '  \033[32mok\033[0m  %s\n' "$*"; }
ko()  { printf '  \033[31mKO\033[0m  %s\n' "$*"; fail=1; }
sql() { docker exec "$PG" psql -X -At -U aicompany -d "$1" -c "$2"; }
gen() { sed -n 's/^generation=//p' "$T/aicompany.meta"; }
writer() { sed -n 's/^writer=//p' "$T/aicompany.meta"; }
lin() { AICOS_HANDOFF_DIR=$T AICOS_HANDOFF_HOST=linux AICOS_HANDOFF_ROOT=$LROOT POSTGRES_DB=ht_linux bash "$H" "$@"; }
win() { AICOS_HANDOFF_DIR=$T AICOS_HANDOFF_HOST=windows AICOS_HANDOFF_ROOT=$WROOT POSTGRES_DB=ht_windows bash "$H" "$@"; }
expect() { [[ $1 == "$2" ]] && ok "$3" || ko "$3 (expected $1, got $2)"; }
drop_all() {
  local d
  for d in $(sql postgres "select datname from pg_database where datname like 'ht\_%'"); do
    sql postgres "drop database $d" >/dev/null
  done
}
finish() { drop_all; rm -rf "$T"; [[ -n ${LISTENER:-} ]] && kill "$LISTENER" 2>/dev/null; }
trap finish EXIT

drop_all
echo "== two copies of $SOURCE"
docker exec "$PG" sh -c "pg_dump -U aicompany --no-owner --exclude-table-data=auth_sessions -f /tmp/ht-source.sql $SOURCE"
for d in ht_linux ht_windows; do
  sql postgres "create database $d" >/dev/null
  docker exec "$PG" psql -X -q -U aicompany -d $d -f /tmp/ht-source.sql >/dev/null
done
docker exec "$PG" rm -f /tmp/ht-source.sql
sql ht_linux "update projects set workspace_path = '$LROOT/AI-Company-Projects/p' || id" >/dev/null
sql ht_linux "update projects set workspace_path = '/elsewhere/kept' where id = (select max(id) from projects)" >/dev/null
P=$(sql ht_linux "select count(*) from projects")
FIRST=$(sql ht_linux "select min(id) from projects")
echo "   projects: $P"

echo "== 1. Linux hands over first"
lin out; expect 0 $? "out succeeds"
expect 1 "$(gen)" "handoff 1"

echo "== 2. Windows takes it, the first time"
win in; expect 0 $? "in succeeds"
expect "C:\\Users\\aicos-test\\AI-Company-Projects\\p$FIRST" "$(sql ht_windows "select workspace_path from projects where id = $FIRST")" "folder moved under the Windows root"
expect 0 "$(sql ht_windows "select count(*) from projects where workspace_path like '$LROOT%'")" "no Linux folder left"
expect /elsewhere/kept "$(sql ht_windows "select workspace_path from projects where id = (select max(id) from projects)")" "a folder outside the root is left alone"
expect 1 "$(sql postgres "select count(*) from pg_database where datname like 'ht\_windows\_prev\_%'")" "the previous database kept as a copy"

echo "== 3. Windows changes and hands over"
sql ht_windows "update projects set name = name || ' (w)' where id = $FIRST" >/dev/null
win out; expect 0 $? "out succeeds"
expect 2 "$(gen)" "handoff 2"
expect windows "$(writer)" "written by windows"

echo "== 4. Linux takes the change"
lin in; expect 0 $? "in succeeds"
expect 1 "$(sql ht_linux "select count(*) from projects where name like '% (w)'")" "the change arrived"
expect "$LROOT/AI-Company-Projects/p$FIRST" "$(sql ht_linux "select workspace_path from projects where id = $FIRST")" "folder moved back under the Linux root"
expect "$P" "$(sql ht_linux "select count(*) from projects")" "same number of projects"

echo "== 5. nothing changed, nothing handed over"
lin out >/dev/null; expect 0 $? "out succeeds"
expect 2 "$(gen)" "still handoff 2"

echo "== 6. sign-in bookkeeping and the skill scan are not changes"
sql ht_linux "insert into security_events (type, principal, detail) select type, principal, 'test' from security_events limit 1" >/dev/null
sql ht_linux "update app_users set last_login_at = now(), failed_attempts = failed_attempts + 1, version = version + 1, updated_at = now()" >/dev/null
sql ht_linux "delete from skill_snapshot where ctid in (select ctid from skill_snapshot limit 3)" >/dev/null
sql ht_linux "insert into skill_sync_events (occurred_at, change, app, location, name, relative_path, detail) select now(), change, app, location, name, relative_path, 'test' from skill_sync_events limit 1" >/dev/null
lin out >/dev/null; expect 2 "$(gen)" "no new handoff"
sql ht_linux "update app_users set display_name = display_name || ' x'" >/dev/null
lin out >/dev/null; expect 3 "$(gen)" "a real change to a user is handed over"
win in >/dev/null; expect 0 $? "Windows takes handoff 3"

echo "== 7. conflict: both changed"
sql ht_linux "update projects set name = name || ' (l)' where id = $FIRST" >/dev/null
sql ht_windows "update tasks set title = title || ' (w2)' where id = (select min(id) from tasks)" >/dev/null
win out >/dev/null; expect 4 "$(gen)" "Windows hands over 4"
lin in 2>/dev/null; expect 3 $? "Linux in: conflict (exit 3)"
expect 1 "$(sql ht_linux "select count(*) from projects where name like '% (l)'")" "the local database untouched"
lin out 2>/dev/null; expect 3 $? "Linux out: conflict (exit 3)"
expect 4 "$(gen)" "the handoff from Windows not overwritten"
ls "$T"/conflict-linux-*.sql >/dev/null 2>&1 && ok "Linux's dump kept aside" || ko "no conflict copy"
lin out 2>/dev/null
expect 1 "$(ls "$T"/conflict-linux-*.sql | wc -l)" "one conflict copy per state, not one per try"
lin status | grep -q 'changes here:  yes' && ok "status shows the local changes" || ko "status"

echo "== 8. use-shared takes Windows"
lin use-shared >/dev/null; expect 0 $? "use-shared succeeds"
expect 1 "$(sql ht_linux "select count(*) from tasks where title like '% (w2)'")" "the change from Windows taken"
expect 0 "$(sql ht_linux "select count(*) from projects where name like '% (l)'")" "the local change set aside"
[[ $(sql postgres "select count(*) from pg_database where datname like 'ht\_linux\_prev\_%'") -ge 1 ]] && ok "Linux's database kept as a copy" || ko "no copy"

echo "== 9. keep-local hands over on top"
sql ht_windows "update projects set name = name || ' (w3)' where id = $FIRST" >/dev/null
sql ht_linux "update projects set name = name || ' (l3)' where id = $FIRST" >/dev/null
win out >/dev/null
lin keep-local >/dev/null; expect 0 $? "keep-local succeeds"
expect linux "$(writer)" "the handoff is now Linux's"
ls "$T"/replaced-*-windows.sql >/dev/null 2>&1 && ok "the replaced handoff kept as a file" || ko "no replaced file"

echo "== 10. a damaged handoff is refused"
win use-shared >/dev/null
sql ht_linux "update projects set name = name || ' (z)' where id = $FIRST" >/dev/null
lin out >/dev/null
echo "-- damaged" >> "$T/aicompany.sql"
before=$(sql ht_windows "select name from projects where id = $FIRST")
win in 2>/dev/null; expect 1 $? "refused (exit 1)"
expect "$before" "$(sql ht_windows "select name from projects where id = $FIRST")" "Windows's database untouched"
lin keep-local >/dev/null

echo "== 11. no import while the database is in use"
sql ht_windows "update projects set name = name || ' (y)' where id = $FIRST" >/dev/null
win in >/dev/null 2>&1; win out >/dev/null 2>&1; win keep-local >/dev/null
docker exec -d "$PG" psql -U aicompany -d ht_linux -c "select pg_sleep(8)"
sleep 1
lin in 2>/dev/null; expect 1 $? "refused (exit 1)"
expect 0 "$(sql postgres "select count(*) from pg_database where datname = 'ht_linux_handoff'")" "no temporary database left"
sleep 8
lin in >/dev/null; expect 0 $? "taken once the database is free"

echo "== 12. watch hands over while the control plane runs, and once more when it stops"
PORT=$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
python3 -m http.server -b 127.0.0.1 "$PORT" >/dev/null 2>&1 & LISTENER=$!
sleep 1
g0=$(gen)
AICOS_BACKEND_PORT=$PORT AICOS_HANDOFF_INTERVAL=2 AICOS_HANDOFF_DIR=$T AICOS_HANDOFF_HOST=linux \
  AICOS_HANDOFF_ROOT=$LROOT POSTGRES_DB=ht_linux bash "$H" watch >"$T/watch.log" 2>&1 & WATCH=$!
sql ht_linux "update projects set name = name || ' (v1)' where id = $FIRST" >/dev/null
sleep 6
expect $((g0 + 1)) "$(gen)" "handed over while running"
sql ht_linux "update projects set name = name || ' (v2)' where id = $FIRST" >/dev/null
kill "$LISTENER"; LISTENER=
for _ in $(seq 15); do kill -0 "$WATCH" 2>/dev/null || break; sleep 1; done
kill -0 "$WATCH" 2>/dev/null && { ko "watch still running"; kill "$WATCH"; } || ok "watch stopped with the control plane"
expect $((g0 + 2)) "$(gen)" "the last change handed over at the stop"

echo "== 13. a helper with Windows line endings still works"
C=$(mktemp -d); cp "$HERE"/db-handoff.sh "$HERE"/db-handoff-pg.sh "$C"/; sed -i 's/$/\r/' "$C/db-handoff-pg.sh"
AICOS_HANDOFF_DIR=$T AICOS_HANDOFF_HOST=linux AICOS_HANDOFF_ROOT=$LROOT POSTGRES_DB=ht_linux bash "$C/db-handoff.sh" status >/dev/null
expect 0 $? "status with a CRLF helper"
rm -rf "$C"

echo
(( fail )) && echo "RESULT: FAILED" || echo "RESULT: all passed"
exit $fail
