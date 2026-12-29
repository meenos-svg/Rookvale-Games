#!/bin/bash
# Fetches the published program of the open world if it is a new one, and goes back to the one before if the new one does not start.
# The page holds: server.cms (the program, locked for this machine alone) and height.bin.gz. The models come from the page's own files, checked by their sums.
set -euo pipefail
PAGE=${PAGE:-https://meenos-svg.github.io/Rookvale-Games} ROOT=${ROOT:-/opt/rookworlds} KEYS=${KEYS:-/etc/rookworlds} DB=${DB:-/var/lib/rookworlds} CTL=${CTL:-systemctl} HEALTH=${HEALTH:-http://127.0.0.1:8787/health}
exec 9>"$ROOT/.lock"; flock -n 9 || exit 0
T=$(mktemp -d "$ROOT/.new.XXXXXX"); trap 'rm -rf "$T"' EXIT; chmod 755 "$T"
curl -fsS -m 60 "$PAGE/worlds/server.cms" -o "$T/server.cms"
V=$(sha256sum "$T/server.cms" | cut -c1-16)
[ "$(readlink "$ROOT/current" 2>/dev/null)" = "$ROOT/v-$V" ] && exit 0
# one that did not start is not tried again and again
[ -f "$ROOT/bad" ] && [ "$(cat "$ROOT/bad")" = "$V" ] && exit 0
openssl cms -decrypt -binary -inform DER -in "$T/server.cms" -inkey "$KEYS/key.pem" -recip "$KEYS/cert.pem" -out "$T/p.tgz"
mkdir "$T/v"; tar -xzf "$T/p.tgz" -C "$T/v" --no-same-owner
while read -r sum name; do
  old="$ROOT/current/city/$name"
  if [ -f "$old" ] && echo "$sum  $old" | sha256sum -c --status; then cp "$old" "$T/v/city/$name"; else curl -fsS -m 120 "$PAGE/$name?h=${sum:0:16}" -o "$T/v/city/$name"; echo "$sum  $T/v/city/$name" | sha256sum -c --status; fi
done < "$T/v/files.txt"
read -r sum _ < "$T/v/height.txt"; curl -fsS -m 120 "$PAGE/worlds/height.bin.gz?h=${sum:0:16}" | gzip -d > "$T/v/server/height.bin"; echo "$sum  $T/v/server/height.bin" | sha256sum -c --status
chmod -R u=rwX,go=rX "$T/v"; rm -rf "$ROOT/v-$V"; mv "$T/v" "$ROOT/v-$V"
OLD=$(readlink "$ROOT/current" 2>/dev/null || true)
use() { ln -sfn "$1" "$ROOT/.cur"; mv -T "$ROOT/.cur" "$ROOT/current"; $CTL restart rookworlds; }
use "$ROOT/v-$V"
for _ in $(seq 60); do sleep 2; if curl -fsS -m 3 "$HEALTH" 2>/dev/null | grep -q '"ready":true'; then
  rm -f "$ROOT/bad"; for d in "$ROOT"/v-*; do [ "$d" = "$ROOT/v-$V" ] || [ "$d" = "$OLD" ] || rm -rf "$d"; done; echo "runs version $V"; exit 0; fi; done
echo "version $V did not start"; echo "$V" > "$ROOT/bad"; if [ -n "$OLD" ]; then use "$OLD"; echo 'went back to the one before'; fi; exit 1
