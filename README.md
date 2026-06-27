# partron-esp — a Partron ESL developer toolkit

Open-source notes, helpers, and working snippets for integrating with **Partron / Rainus
"InforTab" Electronic Shelf Labels (ESL)** — the e-paper price tags, their LAN gateway, and
the admin/Designer apps.

Built from real reverse-engineering and production experience, for fellow developers (and
future me) who need to: understand the gateway HTTP API, trigger scans and onboard tags,
build/preview label layouts, detect barcode/label formats, and reach a gateway that lives
behind store NAT.

> **Unofficial & community-maintained.** Not affiliated with, endorsed by, or supported by
> Partron, Rainus, or any vendor. Everything here is our own work product, generalized and
> sanitized — **no vendor manuals, PDFs, datasheets, or confidential material are included.**
> Behaviors were observed on specific firmware; **verify against your own hardware.**

## Quick start

```bash
# 1. Zero-setup: classify scanned strings with the offline format detector
python3 examples/scan-format-probe/probe.py

# 2. Against a real gateway: configure, then take the full tour
cp .env.example .env && $EDITOR .env        # set GATEWAY_HOST + creds (keep .env out of git)
export ESL_HOST=http://<gateway-ip> ESL_USER=admin ESL_PASS=****
./examples/quickstart-curl/run.sh           # login → scan → discover → preview → push → poll
```

New to the system? Read [docs/system-overview.md](docs/system-overview.md) first, then
[docs/gateway-api.md](docs/gateway-api.md).

## What's inside

```
docs/        the "clean notes" — how the system works, in our own words
snippets/    small reusable helpers, by language (node · python · kotlin · shell · html)
examples/    runnable, copy-pasteable end-to-end examples
tools/       larger tools: the label-design canvas + the esl-proxy reverse proxy
```

## Documentation

**Understand the system**
- [system-overview.md](docs/system-overview.md) — the tiers, roles, server-config knobs
- [glossary.md](docs/glossary.md) — every term (prCode, tagMac, prInfo, placeholder, …)

**The API you build against**
- [gateway-api.md](docs/gateway-api.md) — auth, status feed, **gateway scan**, the
  `ng → req_only2 → ok` lifecycle, editing endpoints (both API surfaces)
- [product-model.md](docs/product-model.md) — the PR-Info slot model + a working slot map
- [tag-sizes.md](docs/tag-sizes.md) — resolution / color catalog by layout prefix

**Labels & layouts**
- [layout-editor.md](docs/layout-editor.md) — Designer endpoints + the layout JSON schema +
  the `productInfoId` binding rule
- [label-formats.md](docs/label-formats.md) — choosing a label/barcode **variant** (the
  headline "MAC vs serial vs product" trick)
- [label-canvas-editor.md](docs/label-canvas-editor.md) — our drag-and-drop editor + backlog

**Barcode scanning**
- [barcode-scanning.md](docs/barcode-scanning.md) — capture transports (wedge / serial /
  rugged-PDA broadcast / camera) and the dispatch bus
- [barcode-formats.md](docs/barcode-formats.md) — **detecting the proper format** of a
  scanned code, and the ESL tag-barcode "opaque key" rule

**Onboarding & operations**
- [onboarding.md](docs/onboarding.md) — commissioning vs onboarding; the sweep + confirm
- [desired-state.md](docs/desired-state.md) — level-triggered reconciliation that self-heals

**Connectivity (behind NAT)**
- [connectivity.md](docs/connectivity.md) — the menu: direct HTTP, reverse proxy, FTP drop,
  device relay, IoT publish, browser bridge
- [esl-over-mqtt.md](docs/esl-over-mqtt.md) — the cloud→edge relay pattern, topics, MQTT hardening

**Safety**
- [hardening.md](docs/hardening.md) — change the default creds, lock down the SSRF proxy, etc.

## Snippets at a glance

- **shell** — `esl-login`, `gateway-scan`, `product-push`, `layout-export`, `gateway-smoke`,
  `publish-esl-command`
- **python** — `esl_client` (admin surface) · `esl_gateway_client` (integration surface) ·
  `label_format` · `barcode_format` · `onboard_tags` · `tag_sizes`
- **node / TS** — `esl-client.ts` (framework-agnostic) · `esl-gateway-client.ts` (raw wire) ·
  `device-relay-client.ts` · `edge-command-relay.js` · `scan-dispatch.js`
- **kotlin** — scanner capture & classification (`WedgeScanCapture`, `SerialScannerDecoder`,
  `RuggedScanner*`, `ScanClassifier`, `EslTagBarcode`, `barcode_format`'s peers), IoT
  (`IotMqttClient`, `IotTopics`), and the `EslApi` / `GlassImageLoader` fleet helpers

## Tools

- [tools/label-editor](tools/label-editor) — a single-file, zero-dependency label-design
  canvas (open `index.html` in a browser).
- [tools/esl-proxy](tools/esl-proxy) — dockerized nginx reverse proxy that makes a behind-NAT
  ESL box reachable on ports you control.

## Contributing & license

PRs welcome — see [CONTRIBUTING.md](CONTRIBUTING.md), which also lists exactly what must
never be committed (vendor PDFs, real creds, internal IPs, customer data, real MACs).
Licensed under the [MIT License](LICENSE).
