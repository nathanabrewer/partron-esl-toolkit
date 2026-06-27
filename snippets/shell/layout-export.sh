#!/usr/bin/env bash
# Env: DESIGNER (http://<esl-host>:8000), CK (cookie jar). Args: <layout.json> [layoutId]
set -euo pipefail
: "${DESIGNER:?e.g. http://<esl-host>:8000}" ; : "${CK:?}"
FILE="${1:?path to layout JSON}"; ID="${2:-}"

# export (save). Body MUST contain "serverIp":"localhost","serverPort":"80".
curl -fsS -b "$CK" -X POST "$DESIGNER/export?ip=localhost&port=80" \
  -H 'Content-Type: application/json' --data @"$FILE"; echo

# verify by loading it back
[ -n "$ID" ] && curl -fsS -b "$CK" "$DESIGNER/load/$ID?ip=localhost&port=80"
# list all layouts:  curl -b "$CK" "$DESIGNER/server/layout?ip=&port="
