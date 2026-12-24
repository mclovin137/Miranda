#!/usr/bin/env bash
# Aplica as migrações num PostgreSQL descartável (só socket local) e roda as provas SQL.
set -euo pipefail
cd "$(dirname "$0")/../.."
PGBIN=${PGBIN:-$(pg_config --bindir)}
test -x "$PGBIN/initdb" || { echo "initdb ausente em $PGBIN" >&2; exit 1; }
dir=$(mktemp -d)
como() { if [ "$(id -u)" = 0 ]; then (cd / && runuser -u postgres -- "$@"); else "$@"; fi; }
[ "$(id -u)" != 0 ] || chown postgres "$dir"
trap 'como "$PGBIN/pg_ctl" -D "$dir/dados" -m immediate stop >/dev/null 2>&1 || true; rm -rf "$dir"' EXIT
como "$PGBIN/initdb" -D "$dir/dados" -A trust -E UTF8 --locale=C >/dev/null
como "$PGBIN/pg_ctl" -D "$dir/dados" -w -l "$dir/log" -o "-c listen_addresses='' -k $dir" start >/dev/null
for arquivo in envios/src/main/resources/db/migration/V*.sql envios/src/test/sql/*.sql; do
  como "$PGBIN/psql" -X -q -v ON_ERROR_STOP=1 -h "$dir" -d postgres >/dev/null <"$arquivo"
  echo "ok $arquivo"
done
