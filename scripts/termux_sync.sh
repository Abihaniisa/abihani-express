#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

cd ~/AbihaniExpress

ENV_FILE="Credentials/abihani.local.env"
if [ ! -f "$ENV_FILE" ]; then
  echo "Error: $ENV_FILE not found."
  exit 1
fi

set -a
tmp_env="$(mktemp)"
tr -d '\r' < "$ENV_FILE" > "$tmp_env"
# shellcheck disable=SC1090
source "$tmp_env"
rm -f "$tmp_env"
set +a

DB_CONN="${DATABASE_URL:-${SUPABASE_DB_URL:-${POSTGRES_URL:-${DB_URL:-}}}}"

CMD="${1:-help}"

case "$CMD" in
  keys)
    awk -F= '/^[A-Za-z_][A-Za-z0-9_]*=/ && $1 !~ /^#/ {
      key=$1
      val=substr($0, index($0, "=")+1)
      gsub(/^[[:space:]]+|[[:space:]]+$/, "", val)
      if (length(val) > 0) print "  " key "=SET (len=" length(val) ")"
      else print "  " key "=EMPTY"
    }' "$ENV_FILE"
    ;;

  db-push)
    if [ -z "$DB_CONN" ]; then
      echo "No Postgres connection URL found in $ENV_FILE. Run './scripts/termux_sync.sh keys' to check variable names."
      exit 1
    fi
    command -v psql >/dev/null 2>&1 || { echo "psql not installed."; exit 1; }
    psql "$DB_CONN" -v ON_ERROR_STOP=1 -f supabase/schema.sql
    ;;

  git-push)
    MSG="${2:-chore: update from Termux}"
    git status --short
    git add -A
    if git diff --cached --quiet; then
      echo "No staged changes to commit."
    else
      git commit -m "$MSG"
    fi
    git push origin main
    ;;

  *)
    echo "Usage: ./scripts/termux_sync.sh [keys | db-push | git-push \"commit msg\"]"
    ;;
esac
