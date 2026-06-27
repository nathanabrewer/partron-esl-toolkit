#!/usr/bin/env bash
# quickstart-curl -- end-to-end against a REAL gateway, using only curl + the shell snippets.
#
#   login -> gateway scan -> discover placeholder tags -> preview -> push -> poll to `ok`.
#
# Requires a reachable Partron ESL admin host. Set the connection env first:
#   export ESL_HOST=http://<gateway-ip>
#   export ESL_USER=admin ESL_PASS=1234        # change from the factory default!
#   ./run.sh
set -euo pipefail
: "${ESL_HOST:?set ESL_HOST, e.g. http://<gateway-ip>}"

SNIP="$(cd "$(dirname "$0")/../../snippets/shell" && pwd)"

echo "==> 1. log in (establishes the shared cookie jar \$CK)"
# shellcheck source=/dev/null
source "$SNIP/esl-login.sh"        # exports CK

echo; echo "==> 2. trigger a fleet-wide gateway scan and wait for it to settle"
bash "$SNIP/gateway-scan.sh"        # discovers freshly-woken tags

echo; echo "==> 3. show placeholder tags (prCode == its own id == awaiting onboarding)"
curl -fsS -b "$CK" "$ESL_HOST/api/tag/status/0" | python3 -c '
import sys, json
rows = json.load(sys.stdin).get("tagList", [])
ph = [r for r in rows if r["prCode"].split(" (")[0] == r["tagMac"]]
print(f"  fleet={len(rows)}  placeholders={len(ph)}")
for r in ph[:10]:
    print(f"    {r[\"tagMac\"]:<12} battery={r.get(\"battery\")} rssi={r.get(\"rssi\")}")'

echo; echo "==> 4. preview + push + confirm one product (edit LAYOUT/PRCODE to taste)"
echo "    (this WRITES to a tag; comment out if you only wanted a read-only tour)"
LAYOUT="${LAYOUT:-2p90c_NORMAL}" PRCODE="${PRCODE:-0123456789012}" bash "$SNIP/product-push.sh"

echo; echo "Done. See docs/onboarding.md to onboard a whole fleet with onboard_tags.py."
