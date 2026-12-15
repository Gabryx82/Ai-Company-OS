#!/usr/bin/env bash
# AI Company OS -- hands the database over between Windows and Linux on the same PC (PHASE 39, ADR-049).
#
# The two systems of a dual boot never run at the same time, and each has its own PostgreSQL. The one
# that stops hands its database over in $AICOS_HOME/handoff, on the Windows disk both can read; the one
# that starts takes it back before its control plane opens the database. scripts/db-handoff.ps1 does
# the same on Windows; both run scripts/db-handoff-pg.sh inside the PostgreSQL container.
#
#   db-handoff.sh in          before the control plane starts: take the handoff if it is newer
#   db-handoff.sh out         hand the database over, if it changed since the last exchange
#   db-handoff.sh watch       while the control plane runs: out every minute, and once more when it stops
#   db-handoff.sh status      what each side holds
#   db-handoff.sh use-shared  after a conflict: take the handoff; this database stays as a copy
#   db-handoff.sh keep-local  after a conflict: hand this database over; the other one stays as a file
#
# Environment: AICOS_HOME (the folder both systems share), AICOS_HANDOFF_DIR (default
# $AICOS_HOME/handoff), AICOS_HANDOFF_HOST (default linux), AICOS_HANDOFF_ROOT (the Windows user folder
# as this system sees it; default the folder that holds AICOS_HOME), POSTGRES_DB, POSTGRES_USER,
# AICOS_POSTGRES_CONTAINER, AICOS_HANDOFF_INTERVAL (seconds, for watch).
# Exit codes: 0 done or nothing to do, 3 conflict (nothing was changed), 1 error.
set -euo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
SELF="$HERE/$(basename "${BASH_SOURCE[0]}")"
HOST_NAME=${AICOS_HANDOFF_HOST:-linux}
AICOS_HOME=${AICOS_HOME:-$HOME/.aicos}
DIR=${AICOS_HANDOFF_DIR:-$AICOS_HOME/handoff}
ROOT=${AICOS_HANDOFF_ROOT:-$(dirname "$AICOS_HOME")}
ROOT=${ROOT%/}
PG=${AICOS_POSTGRES_CONTAINER:-aicompany-postgres}
PGUSER=${POSTGRES_USER:-aicompany}
DB=${POSTGRES_DB:-aicompany}
PORT=${AICOS_BACKEND_PORT:-8081}
KEEP=3
W=/tmp/aicos-handoff

DUMP=$DIR/aicompany.sql
META=$DIR/aicompany.meta
STATE=$DIR/state-$HOST_NAME.meta
LOCKED=0

say() { printf '   %s\n' "$*"; }
die() { printf 'db-handoff: %s\n' "$*" >&2; exit 1; }

cleanup() { if (( LOCKED )); then rmdir "$DIR/.lock" 2>/dev/null || true; fi; }
trap cleanup EXIT

meta_get() {  # file key -> value, "" when missing
  [[ -f $1 ]] || return 0
  sed -e '1s/^\xEF\xBB\xBF//' -e 's/\r$//' "$1" | sed -n "s/^$2=//p" | tail -n 1
}

meta_write() {  # file key=value... -- written beside it, then renamed over it
  local file=$1; shift
  printf '%s\n' "$@" > "$file.tmp-$HOST_NAME"
  mv -f "$file.tmp-$HOST_NAME" "$file"
}

lock() {  # waits up to a minute for another handoff of this system to end
  local _
  mkdir -p "$DIR" || die "cannot write in $DIR"
  for _ in $(seq 60); do
    if mkdir "$DIR/.lock" 2>/dev/null; then LOCKED=1; return 0; fi
    # a lock older than 15 minutes was left by a system switched off halfway
    if [[ -n $(find "$DIR/.lock" -maxdepth 0 -mmin +15 2>/dev/null) ]]; then
      rmdir "$DIR/.lock" 2>/dev/null || true
    else
      sleep 1
    fi
  done
  die "a handoff is already running ($DIR/.lock)"
}

ct() { docker exec -e PGUSER="$PGUSER" "$PG" sh "$W/pg.sh" "$@"; }

prepare() {  # 1 when the container is not running; otherwise waits for PostgreSQL and installs the helper
  [[ $(docker inspect -f '{{.State.Running}}' "$PG" 2>/dev/null) == true ]] || return 1
  local _
  for _ in $(seq 30); do docker exec "$PG" pg_isready -q -U "$PGUSER" && break; sleep 1; done
  docker exec "$PG" pg_isready -q -U "$PGUSER" || die "PostgreSQL ($PG) is not ready"
  docker exec "$PG" mkdir -p "$W"
  # a CR from a Windows checkout would break the helper; it is sent without them
  tr -d '\r' < "$HERE/db-handoff-pg.sh" | docker exec -i "$PG" sh -c "cat > $W/pg.sh"
}

conflict() {  # writer generation time
  cat >&2 <<EOF
db-handoff: CONFLICT -- nothing was changed.
   This database ($HOST_NAME) has changes that were never handed over, and $1 handed over its own
   (handoff $2, $3) after the two last exchanged it. Keep one of the two, with the control plane stopped:
     db-handoff.sh use-shared   take the database from $1; this one stays as a copy (${DB}_prev_...)
     db-handoff.sh keep-local   hand this database over; the one from $1 stays as a file in $DIR
EOF
  exit 3
}

cmd_in() {  # force
  prepare || die "PostgreSQL ($PG) is not running"
  lock
  [[ -f $META ]] || { say "no handoff yet: nothing to take"; return 0; }
  local gen writer at from lgen lfp now out moved fp prev
  gen=$(meta_get "$META" generation); writer=$(meta_get "$META" writer)
  at=$(meta_get "$META" written_at); from=$(meta_get "$META" root)
  lgen=$(meta_get "$STATE" generation); lgen=${lgen:-0}; lfp=$(meta_get "$STATE" fingerprint)
  if (( ! $1 )); then
    if (( gen <= lgen )); then say "up to date (handoff $gen)"; return 0; fi
    if [[ -n $lfp ]]; then
      now=$(ct fingerprint "$DB") || die "cannot read the database $DB"
      [[ -z $now || $now == "$lfp" ]] || conflict "$writer" "$gen" "$at"
    elif ct exists "$DB"; then
      say "first handoff on this system: its database stays as a copy"
    fi
  fi
  ! ct in-use "$DB" || die "the database $DB is in use: stop the control plane first (nothing was changed)"
  docker cp -q "$DUMP" "$PG:$W/in.sql"
  [[ $(ct sha "$W/in.sql") == "$(meta_get "$META" sha256)" ]] \
    || die "the handoff file does not match its description (incomplete?): nothing was changed"
  out=$(ct load "${DB}_handoff" "$W/in.sql" "${from:--}" "$ROOT") || die "the handoff could not be restored: nothing was changed"
  docker exec "$PG" rm -f "$W/in.sql"
  read -r moved fp <<< "$out"
  if ! prev=$(ct swap "$DB" "${DB}_handoff" "$KEEP"); then
    ct drop "${DB}_handoff" || true
    die "the database $DB is in use: stop the control plane first (nothing was changed)"
  fi
  meta_write "$STATE" "generation=$gen" "fingerprint=$fp" "at=$(date -Iseconds)"
  [[ -z $prev ]] || say "the previous database stays as $prev"
  say "took handoff $gen from $writer ($at); project folders moved to $ROOT: $moved"
}

cmd_out() {  # force
  prepare || { say "PostgreSQL ($PG) is not running: nothing to hand over"; return 0; }
  lock
  ct exists "$DB" || die "the database $DB does not exist"
  local gen writer at lgen lfp out fp sha keep next
  gen=$(meta_get "$META" generation); gen=${gen:-0}; writer=$(meta_get "$META" writer)
  at=$(meta_get "$META" written_at)
  lgen=$(meta_get "$STATE" generation); lgen=${lgen:-0}; lfp=$(meta_get "$STATE" fingerprint)
  out=$(ct dump "$DB") || die "the dump of $DB failed"
  read -r fp sha <<< "$out"
  if (( ! $1 )) && [[ $fp == "$lfp" ]]; then
    if (( gen > lgen )); then
      say "nothing new here; handoff $gen from $writer is newer and will be taken at the next start"
    else
      say "nothing new to hand over (handoff $lgen)"
    fi
    return 0
  fi
  if (( ! $1 && gen > lgen )); then
    keep="$DIR/conflict-$HOST_NAME-${fp:0:12}.sql"  # one copy per state of this database
    [[ -f $keep ]] || docker cp -q "$PG:$W/out.sql" "$keep"
    conflict "$writer" "$gen" "$at"
  fi
  if (( gen > lgen )) && [[ -f $DUMP ]]; then
    cp "$DUMP" "$DIR/replaced-$gen-$writer.sql"
    say "the handoff it replaces stays as $DIR/replaced-$gen-$writer.sql"
  fi
  next=$(( (gen > lgen ? gen : lgen) + 1 ))
  docker cp -q "$PG:$W/out.sql" "$DUMP.tmp-$HOST_NAME"
  [[ $(sha256sum "$DUMP.tmp-$HOST_NAME" | cut -d' ' -f1) == "$sha" ]] || die "the copy of the dump is damaged: nothing handed over"
  mv -f "$DUMP.tmp-$HOST_NAME" "$DUMP"
  meta_write "$META" "generation=$next" "writer=$HOST_NAME" "written_at=$(date -Iseconds)" \
    "root=$ROOT" "sha256=$sha" "fingerprint=$fp"
  meta_write "$STATE" "generation=$next" "fingerprint=$fp" "at=$(date -Iseconds)"
  say "handed over (handoff $next)"
}

cmd_status() {
  prepare || die "PostgreSQL ($PG) is not running"
  lock
  local gen lgen lfp now
  gen=$(meta_get "$META" generation); lgen=$(meta_get "$STATE" generation); lfp=$(meta_get "$STATE" fingerprint)
  now=$(ct fingerprint "$DB")
  echo "   folder:        $DIR"
  if [[ -f $META ]]; then
    echo "   handoff:       $gen, from $(meta_get "$META" writer), $(meta_get "$META" written_at)"
  else
    echo "   handoff:       none yet"
  fi
  echo "   this system:   $HOST_NAME, last exchanged ${lgen:-nothing}"
  if [[ -z $lfp ]]; then echo "   changes here:  unknown (never exchanged)"
  elif [[ $now == "$lfp" ]]; then echo "   changes here:  none"
  else echo "   changes here:  yes, not handed over yet"; fi
  if [[ -n $gen ]] && (( gen > ${lgen:-0} )); then echo "   to take:       handoff $gen, at the next start"; fi
}

cmd_watch() {  # out every interval while the control plane listens; once more when it stops
  local interval=${AICOS_HANDOFF_INTERVAL:-60} seen=0 waited=0
  while :; do
    sleep "$interval"
    if (exec 3<>"/dev/tcp/127.0.0.1/$PORT") 2>/dev/null; then
      seen=1
      bash "$SELF" out || true
    elif (( seen )); then
      bash "$SELF" out || true
      return 0
    elif (( (waited += interval) > 900 )); then
      return 0  # the control plane never came up
    fi
  done
}

command -v docker >/dev/null || die "docker is not available"
case ${1:-} in
  in)         cmd_in 0 ;;
  out)        cmd_out 0 ;;
  use-shared) cmd_in 1 ;;
  keep-local) cmd_out 1 ;;
  status)     cmd_status ;;
  watch)      cmd_watch ;;
  *)          awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$SELF"; exit 1 ;;
esac
