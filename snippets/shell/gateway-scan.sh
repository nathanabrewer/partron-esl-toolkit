#!/usr/bin/env bash
# gateway-scan.sh -- trigger a gateway (G/W) scan, then poll until it settles.
#
# Forces the gateway to inventory tags NOW instead of waiting for the slow auto
# sweep (gw_status_interval_sec, often 600s). Freshly-woken tags get discovered
# on demand. The response is ACCEPTANCE (queued), not completion -- so we poll.
#
# Env:   ESL_HOST, CK (cookie jar from esl-login.sh)
# Args:  optional tag ids to target; none = fleet-wide discovery scan.
set -euo pipefail
: "${ESL_HOST:?}" ; : "${CK:?run esl-login.sh first}"

# build {"cmd":2,"tagList":[...]}   (cmd 0=status check, 1=battery, 2=G/W scan)
if [ "$#" -gt 0 ]; then
  list=$(printf '"%s",' "$@"); list="[${list%,}]"
else
  list="[]"   # empty + cmd:2 = discover newly-woken tags fleet-wide
fi
echo "Triggering G/W scan: $list"
curl -fsS -b "$CK" -X POST "$ESL_HOST/api/tag/status/check" \
  -H 'Content-Type: application/json' --data "{\"cmd\":2,\"tagList\":$list}"; echo

# poll until the collection run goes idle
for i in $(seq 1 40); do
  sleep 3
  active=$(curl -fsS -b "$CK" "$ESL_HOST/api/server/time" \
           | grep -o '"is_started_tag_statue":[a-z]*' | cut -d: -f2)
  echo "  poll $i: active=$active"
  [ "$active" = "false" ] && break
done

# read discovered tags. A freshly-discovered, unassigned tag shows up in
# PLACEHOLDER state -- its prCode equals its own id (prCode == tagMac).
curl -fsS -b "$CK" "$ESL_HOST/api/tag/status/0"; echo
# stop a stuck run:  curl -b "$CK" -X POST "$ESL_HOST/api/tag/status/check/stop"
