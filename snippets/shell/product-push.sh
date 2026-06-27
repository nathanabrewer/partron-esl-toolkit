#!/usr/bin/env bash
# product-push.sh -- preview, commit, then confirm one product on the admin app.
#
# Uses the :80 "/view/*" surface, where a product is a POSITIONAL array:
#   [id, selected, layoutId, prCode, prInfo0..9, nfc]   (see docs/product-model.md)
# {result:ok} from the commit means QUEUED, not displayed -- so we poll the
# status feed for the lifecycle ng -> req_only2 -> ok.
#
# Env: ESL_HOST, CK (from esl-login.sh), optional LAYOUT, PRCODE.
set -euo pipefail
: "${ESL_HOST:?}" ; : "${CK:?}"
LAYOUT="${LAYOUT:-2p90c_NORMAL}"
PRCODE="${PRCODE:-0123456789012}"
ROW="[\"0\",true,\"$LAYOUT\",\"$PRCODE\",\"$PRCODE\",\"Demo Item\",\"\",\"\$9.99\",\"\$7.99\",\"Sale\",\"\",\"Beer\",\"Vendor\",\"\",\"\"]"

# 1) preview -- returns the exact base64 BMP the tag will show. No push.
curl -fsS -b "$CK" -X POST "$ESL_HOST/view/make/image/list" \
  -H 'Content-Type: application/json' --data "$ROW" \
  | python3 -c 'import sys,json,base64; d=json.load(sys.stdin); open("preview.bmp","wb").write(base64.b64decode(d["data"][0])); print("wrote preview.bmp")'

# 2) commit -- note the extra [] (the endpoint takes an array-of-arrays)
curl -fsS -b "$CK" -X POST "$ESL_HOST/view/update/product" \
  -H 'Content-Type: application/json' --data "[$ROW]"
echo "  ^ {result:ok} = QUEUED, not displayed"

# 3) confirm via the status feed (ng -> req_only2 -> ok)
for i in $(seq 1 24); do
  sleep 5
  r=$(curl -fsS -b "$CK" "$ESL_HOST/api/tag/status/0" | python3 -c "
import sys, json
rows = json.load(sys.stdin).get('tagList', [])
m = [x for x in rows if x['prCode'].split(' (')[0] == '$PRCODE']
print(m[0]['result'] if m else 'not-found')")
  echo "  poll $i: $r"
  [ "$r" = ok ] && { echo "delivered"; break; }
done
