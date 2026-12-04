#!/data/data/com.termux/files/usr/bin/bash
set -e
EX=(-not -path '*/build/*' -not -path '*/.gradle/*' -not -path '*/.git/*' -not -path '*/.inspect2.sh')
echo "=== KOTLIN FILES (path only) ==="
find app/src/main/java -type f -name '*.kt' "${EX[@]}" | sort
echo
echo "=== RES FILES (names only) ==="
find app/src/main/res -type f "${EX[@]}" | sort
echo
echo "=== OTHER APP FILES ==="
find app -maxdepth 2 -type f "${EX[@]}" -not -path '*/src/main/java/*' -not -path '*/src/main/res/*' | sort
echo
echo "=== MANIFEST FACTS ==="
M=app/src/main/AndroidManifest.xml
grep -Eo 'package="[^"]+"' "$M" 2>/dev/null || echo "(no package= attr — check namespace in build.gradle.kts)"
echo "-- activities/services/receivers declared --"
grep -Eo '<(activity|service|receiver|provider)[^>]*android:name="[^"]+"' "$M" 2>/dev/null | sed -E 's/.*android:name="([^"]+)".*/\1/' | sort -u
echo "-- permissions --"
grep -Eo 'android.permission.[A-Z_]+' "$M" 2>/dev/null | sort -u
echo
echo "=== app/build.gradle.kts SHAPE ==="
A=app/build.gradle.kts
echo "-- namespace / applicationId --"
grep -E 'namespace|applicationId' "$A" 2>/dev/null || true
echo "-- plugins --"
grep -E '^\s*id\(' "$A" 2>/dev/null | head -20
echo "-- key deps (names only) --"
grep -Ei 'compose|navigation|coil|hilt|dagger|koin|supabase|ktor|room|paging|exoplayer|firebase|postgres|exposed|material3' "$A" 2>/dev/null | sed -E 's/^[[:space:]]+//' | head -40
echo
echo "=== VERSION CATALOG? ==="
[ -f gradle/libs.versions.toml ] && echo "✓ libs.versions.toml present" || echo "✗ no version catalog"
echo
echo "=== NAMESPACE USAGE (who imports which root) ==="
echo "-- files importing com.abihani.express --"
grep -rl 'com\.abihani\.express' app/src/main/java --include='*.kt' "${EX[@]}" 2>/dev/null | wc -l
echo "-- files importing com.abihaniexpress --"
grep -rl 'com\.abihaniexpress' app/src/main/java --include='*.kt' "${EX[@]}" 2>/dev/null | wc -l
echo
echo "=== SECRET-LEAK GUARD (counts only, NO values) ==="
for d in scripts supabase placeholders.txt setup_abihani_express.sh .github; do
  [ -e "$d" ] || continue
  c=$(grep -rIiE 'password|secret|api[_-]?key|token|service_role|postgres://|postgresql://' "$d" 2>/dev/null | wc -l)
  echo "  $d  suspicious_matches=$c"
done
echo
echo "=== SUPABASE TREE (names only) ==="
find supabase -type f "${EX[@]}" 2>/dev/null | sort
echo
echo "=== SCRIPTS + ROOT SHAPE ==="
find scripts -type f "${EX[@]}" 2>/dev/null | sort
[ -f placeholders.txt ] && echo "placeholders.txt size=$(wc -l < placeholders.txt) lines"
