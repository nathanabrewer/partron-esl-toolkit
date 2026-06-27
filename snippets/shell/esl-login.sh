#!/usr/bin/env bash
# esl-login.sh -- establish a session cookie jar for the Partron ESL admin app.
#
# The admin app (the :80 "/view/*" surface) authenticates with a signed Flask
# session cookie only -- no API token, no CSRF. Log in once, reuse the cookie.
#
# Usage:  source esl-login.sh   (then reuse $CK with: curl -b "$CK" ...)
# Env:    ESL_HOST   base URL, e.g. http://<gateway-ip>
#         ESL_USER   admin   (Partron factory default -- change it)
#         ESL_PASS   1234    (Partron factory default -- change it)
set -euo pipefail
: "${ESL_HOST:?set ESL_HOST, e.g. http://<gateway-ip>}"
ESL_USER="${ESL_USER:-admin}"
ESL_PASS="${ESL_PASS:-1234}"
CK="${CK:-$(mktemp -t esl-ck)}"; export CK

curl -fsS -c "$CK" -X POST "$ESL_HOST/view/login" \
  --data-urlencode "id=$ESL_USER" \
  --data-urlencode "password=$ESL_PASS" \
  --data-urlencode "next=" -o /dev/null
echo "Logged in; cookie jar: $CK"

# sanity check (also reports whether a collection/scan is currently running)
curl -fsS -b "$CK" "$ESL_HOST/api/server/time"; echo
