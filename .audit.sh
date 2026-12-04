#!/data/data/com.termux/files/usr/bin/bash
set -e
hits() {
  local target="$1"
  grep -rniE 'service_role|SUPABASE_SERVICE|postgres(ql)?://|password[[:space:]]*=|DB_PASSWORD|JWT_SECRET|BEGIN PRIVATE KEY|AIza[0-9A-Za-z_-]{35}' \
    "$target" 2>/dev/null \
    | awk -F: '{print "  "$1":"$2}' \
    | sed 's/:[0-9]*$//;s/$//' \
    | sort -u || true
}
for t in setup_abihani_express.sh supabase .github placeholders.txt scripts; do
  [ -e "$t" ] || continue
  echo "--- $t ---"
  hits "$t"
done
echo
echo "=== .gitignore covers? (yes/no only) ==="
for pat in 'Credentials/' 'abihani.local.env' 'local.properties' 'google-services.json'; do
  if grep -qF "$pat" .gitignore 2>/dev/null; then echo "  ✓ $pat"; else echo "  ✗ $pat  ← missing"; fi
done
echo
echo "=== app/src/main/assets or raw/ present? ==="
find app/src/main/assets app/src/main/res/raw -type f 2>/dev/null || echo "  none (good)"
