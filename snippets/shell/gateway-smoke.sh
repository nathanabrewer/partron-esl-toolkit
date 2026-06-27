#!/usr/bin/env bash
# gateway-smoke.sh — poke a Rainus/InforTab ESL gateway directly (HTTP Basic).
set -euo pipefail

GW="${GATEWAY_HOST:-http://<gateway-ip>:80}"   # gateway base URL
USER="${ESL_USER:-admin}"
PASS="${ESL_PASS:-<password>}"
STORE="${STORE_CODE:-<store-code>}"
AUTH=(-u "${USER}:${PASS}")

echo "== gateway health =="
curl -s "${AUTH[@]}" "${GW}/api/status/gw"; echo

echo "== full tag roster (0 = all) =="
curl -s "${AUTH[@]}" "${GW}/api/tag/status/0"; echo

echo "== installed layouts (note the TRAILING SLASH) =="
curl -s "${AUTH[@]}" "${GW}/api/layout/"; echo

echo "== upsert a product =="
curl -s "${AUTH[@]}" -H 'Content-Type: application/json' "${GW}/api/product" -d "{
  \"taskId\": -1, \"priorTaskId\": -1, \"storeCode\": \"${STORE}\",
  \"product\": [{ \"layoutId\": \"2p90c_NORMAL\", \"prCode\": \"DEMO001\",
    \"secondCode\": \"012345678905\",
    \"prInfo\": [\"012345678905\",\"Demo Product\",\"\",\"\$9.99\",\"\",\"Normal\",\"\",\"\",\"\"],
    \"nfc\": \"\" }] }"; echo

echo "== assign a tag (use a real MAC, colonless uppercase) =="
curl -s "${AUTH[@]}" -H 'Content-Type: application/json' "${GW}/api/tag/assign" -d "{
  \"priorTaskId\": -1, \"storeCode\": \"${STORE}\",
  \"tagList\": [{ \"tagMac\": \"2F50ABCGA\", \"prCode\": \"DEMO001\" }] }"; echo

echo "== flash that tag's LED (red, 1 min) =="
curl -s "${AUTH[@]}" -H 'Content-Type: application/json' "${GW}/api/tag/led" -d "{
  \"taskId\": -1, \"priorTaskId\": -1,
  \"product\": [{ \"prCode\": \"DEMO001\", \"ledState\": 1, \"ledBrightness\": 1,
    \"blinkingSpeed\": 0, \"duration\": 1 }] }"; echo
