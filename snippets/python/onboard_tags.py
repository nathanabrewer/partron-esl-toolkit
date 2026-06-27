#!/usr/bin/env python3
"""Onboard every placeholder (self-registered, unassigned) tag that is reachable on the gateway.
Stamps each with an onboarding layout: TITLE / barcode / MAC. Dry-run unless --push.

Usage:
  python3 onboard_tags.py                       # dry-run: list what WOULD be onboarded
  python3 onboard_tags.py --push                # push to all reachable placeholders
  python3 onboard_tags.py --push --confirm      # push, then poll until ok/ng
  python3 onboard_tags.py --only 2F50AAAAGA,2F50BBBBGA
Env: ESL_HOST, ESL_USER (admin), ESL_PASS (1234), ESL_LAYOUT (2p13_4c_ONBOARD)."""
import os, sys
from esl_client import ESLClient          # S4
from label_format import build_label_row  # S5

LAYOUT = os.environ.get("ESL_LAYOUT", "2p13_4c_ONBOARD")
PUSH    = "--push" in sys.argv
CONFIRM = "--confirm" in sys.argv
ONLY    = (set(sys.argv[sys.argv.index("--only") + 1].split(",")) if "--only" in sys.argv else None)

base = lambda p: (p or "").split(" (")[0].strip()
c = ESLClient().login()

targets = []
for r in c.fleet():
    bc, pr, mac = r["barcode"], base(r["pr_code"]), r["tag_mac"]
    online = r["gw_ip"] not in ("-", "", None)
    if pr == bc and online and (ONLY is None or bc in ONLY):     # placeholder & reachable
        targets.append({"barcode": bc, "mac": mac, "gw": r["gw_ip"]})

print(f"Fleet placeholder+reachable to onboard: {len(targets)}"
      + (f" (filtered {sorted(ONLY)})" if ONLY else ""))
for t in targets:
    print(f"  {t['barcode']:<12} mac={t['mac']:<18} gw={t['gw']}")

if not PUSH:
    print("\nDRY-RUN. Re-run with --push to apply."); sys.exit(0)

for t in targets:
    # serial variant: barcode encodes the serial, text shows the MAC
    row = build_label_row(LAYOUT, mac=t["mac"], serial=t["barcode"], variant="serial")
    print(f"  push {t['barcode']:<12} -> {c.upsert([row]).get('result')}")

if CONFIRM:
    print("\nConfirming (ng -> req_only2 -> ok)...")
    for bc, res in c.wait_for([t["barcode"] for t in targets]).items():
        print(f"  {res.upper():7} {bc}")
else:
    print("\nQueued. 'ok' = queued, not displayed. Poll /api/tag/status/0 to confirm.")
