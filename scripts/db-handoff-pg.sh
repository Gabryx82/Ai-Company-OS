#!/bin/sh
# AI Company OS -- the database half of the handoff between Windows and Linux (PHASE 39, ADR-049).
#
# Runs inside the PostgreSQL container: scripts/db-handoff.sh (Linux) and scripts/db-handoff.ps1
# (Windows) copy it there and call it, so the dump, its fingerprint and the restore are the same
# commands, with the same tools, on both systems. The host scripts keep the files and decide.
#
#   dump DB                   DB -> $W/out.sql; prints "<fingerprint> <sha256>"
#   fingerprint DB            prints the fingerprint of DB, nothing when DB does not exist
#   load NEW FILE FROM TO     NEW from FILE (one transaction); project folders under the root FROM
#                             ("-" for none) moved under TO; prints "<folders moved> <fingerprint>"
#   swap DB NEW KEEP          DB becomes DB_prev_<time>, NEW becomes DB, KEEP copies are kept;
#                             prints the copy's name; exit 4 when DB is in use
#   sha FILE | exists DB | in-use DB | drop DB
#
# Roots are given without their last separator: C:\Users\gabry, /mnt/windows/Users/gabry.
set -eu
: "${PGUSER:=aicompany}"
PGOPTIONS='-c client_min_messages=warning'
export PGUSER PGOPTIONS
W=/tmp/aicos-handoff

die() { echo "db-handoff-pg: $*" >&2; exit 1; }

name() {  # only plain names reach the SQL below unquoted
  case $1 in ''|*[!a-z0-9_]*) die "not a database name: $1" ;; esac
}

q() {  # database sql
  db=$1; shift
  psql -X -At -v ON_ERROR_STOP=1 -d "$db" -c "$*"
}

exists() { [ "$(q postgres "select count(*) from pg_database where datname = '$1'")" = 1 ]; }

in_use() { [ "$(q postgres "select count(*) from pg_stat_activity where datname = '$1' and pid <> pg_backend_pid()")" != 0 ]; }

sha() { sha256sum "$1" | cut -d' ' -f1; }

# What the operator changed, and nothing else: no comments, no login events or sessions, no sign-in
# bookkeeping on the users (last login, failed attempts, lock, row version), no skill scan (each system
# scans its own folders every few minutes). A database counts as changed only when this does.
fp() {
  awk '
    copy && $0 == "\\." { copy = 0; masked = 0; print; next }
    copy == 2 { next }
    copy == 1 && masked {
      n = split($0, f, "\t"); line = ""
      for (i = 1; i <= n; i++) line = line (i > 1 ? "\t" : "") (i in mask ? "" : f[i])
      print line; next
    }
    copy == 1 { print; next }
    /^COPY public\.(security_events|skill_snapshot|skill_sync_events) / { copy = 2; next }
    /^COPY public\.app_users / {
      h = $0; sub(/^[^(]*\(/, "", h); sub(/\).*$/, "", h)
      n = split(h, cols, ", ")
      split("", mask); masked = 0
      for (i = 1; i <= n; i++)
        if (cols[i] ~ /^(last_login_at|failed_attempts|locked_until|version|updated_at)$/) { mask[i] = 1; masked = 1 }
      copy = 1; print; next
    }
    /^COPY / { copy = 1; print; next }
    /^--/ { next }
    /public\.(security_events|skill_snapshot|skill_sync_events|auth_sessions)_/ { next }
    { print }
  ' "$1" | sha256sum | cut -d' ' -f1
}

dump() {  # database -> $W/out.sql
  rm -f "$W/raw.sql" "$W/out.sql"
  pg_dump --no-owner --no-privileges --exclude-table-data=auth_sessions -f "$W/raw.sql" "$1"
  # \restrict lines carry a new random key on every dump, and a psql older than 17.6 refuses them.
  sed -e '/^\\restrict /d' -e '/^\\unrestrict /d' "$W/raw.sql" > "$W/out.sql"
  rm -f "$W/raw.sql"
}

move_folders() {  # database from to -> number of projects moved
  db=$1 from=$2 to=$3
  case $from in -) from= ;; esac  # "-": the handoff named no root (Windows PowerShell drops empty arguments)
  if [ -z "$from" ] || [ -z "$to" ] || [ "$from" = "$to" ]; then echo 0; return; fi
  case $from in *\\*) fs='\' ;; *) fs=/ ;; esac
  case $to in *\\*) ts='\' ;; *) ts=/ ;; esac
  # A Windows root is compared without case, as Windows compares paths.
  psql -X -At -v ON_ERROR_STOP=1 -d "$db" -v from="$from" -v to="$to" -v fs="$fs" -v ts="$ts" <<'SQL'
with moved as (
  update projects
     set workspace_path = :'to' || :'ts' || replace(substr(workspace_path, length(:'from') + 2), :'fs', :'ts')
   where case when :'fs' = '\'
              then lower(left(workspace_path, length(:'from') + 1)) = lower(:'from' || :'fs')
              else starts_with(workspace_path, :'from' || :'fs') end
  returning 1)
select count(*) from moved;
SQL
}

mkdir -p "$W"
op=${1:-}; [ $# -gt 0 ] && shift
case $op in
  dump)
    name "$1"; dump "$1"; echo "$(fp "$W/out.sql") $(sha "$W/out.sql")" ;;
  fingerprint)
    name "$1"; exists "$1" || exit 0; dump "$1"; fp "$W/out.sql" ;;
  load)
    name "$1"; [ -f "$2" ] || die "no file $2"
    q postgres "drop database if exists $1" >/dev/null
    q postgres "create database $1" >/dev/null
    if ! psql -X -q -1 -v ON_ERROR_STOP=1 -d "$1" -f "$2" >/dev/null; then
      q postgres "drop database if exists $1" >/dev/null
      die "the handoff could not be restored"
    fi
    moved=$(move_folders "$1" "$3" "$4")
    dump "$1"; echo "$moved $(fp "$W/out.sql")" ;;
  swap)
    name "$1"; name "$2"; prev=
    if exists "$1"; then
      in_use "$1" && exit 4
      prev="$1_prev_$(date +%Y%m%d%H%M%S)"
      q postgres "alter database $1 rename to $prev" >/dev/null
    fi
    q postgres "alter database $2 rename to $1" >/dev/null
    q postgres "select datname from pg_database where datname like '$1\_prev\_%' order by datname desc offset ${3:-3}" |
      while read -r old; do [ -n "$old" ] && q postgres "drop database $old" >/dev/null; done
    echo "$prev" ;;
  sha)     sha "$1" ;;
  exists)  name "$1"; exists "$1" ;;
  in-use)  name "$1"; in_use "$1" ;;
  drop)    name "$1"; q postgres "drop database if exists $1" >/dev/null ;;
  *)       die "unknown operation: $op" ;;
esac
