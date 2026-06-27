#!/usr/bin/env bash
# Publish a typed ESL job (or a generic LAN proxy command) to a terminal.
# Topic prefix is generic (`<app>`); set APP to your own namespace.
set -euo pipefail

APP="${APP:-myapp}"                 # topic prefix (was an internal value)
SITE="${SITE:?site id}"
TERMINAL="${TERMINAL:?terminal key/serial}"
REGION="${AWS_REGION:-us-east-1}"
BASE="$APP/site/$SITE/terminal/$TERMINAL"

# Example 1: typed ESL LED "find" blink on a product code.
aws iot-data publish --region "$REGION" \
  --topic "$BASE/cmd/esl/led" \
  --cli-binary-format raw-in-base64-out \
  --payload '{"id":"job-1","prCode":"012345678905","ledState":2,"durationMinutes":1}'

# Example 2: generic guarded LAN proxy (terminal enforces LAN-only allowlist).
aws iot-data publish --region "$REGION" \
  --topic "$BASE/cmd/proxy" \
  --cli-binary-format raw-in-base64-out \
  --payload '{"id":"job-2","method":"GET","url":"http://LAN_HOST:8080/api/tag/status/0","timeoutMs":8000}'

# Subscribe to the ack in another shell: $BASE/cmd/ack  (echoes {id, ok, result|error}).
