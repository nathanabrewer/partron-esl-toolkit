# Glossary

| Term | Meaning |
|---|---|
| **ESL** | Electronic Shelf Label — an e-paper price/info tag. |
| **Partron / Rainus / InforTab** | Names that appear across this vendor ecosystem's hardware and admin software. |
| **Gateway / AP** | LAN appliance that pushes images to tags over RF and exposes the HTTP API. |
| **Admin server** | The management console (`:80`) — the primary integration surface. See [system-overview.md](system-overview.md). |
| **Layout Designer** | The in-browser label editor app (`:8000`) that renders the tag bitmap server-side. See [layout-editor.md](layout-editor.md). |
| **Interface Builder** | The CSV-over-FTP bulk-ingestion app (`:9000`). |
| **`tag_mac`** | The tag's full hardware MAC. **May contain non-hex chars** — never hex-strip it. See [barcode-formats.md](barcode-formats.md). |
| **`barcode`** | The short printed serial on a tag; doubles as the address/`prCode` key. |
| **`prCode`** | Product code a tag binds to (the join key for content/LED/page). A **placeholder** tag has `prCode == barcode`. |
| **`prInfo` / PR Info** | The generic content slots (`0..9` on the admin surface, `0..8` on the integration surface). Meaning is layout-defined. See [product-model.md](product-model.md). |
| **`productInfoId`** | A layout element's binding: `N` = PR Info slot N; `-1` = static. See [layout-editor.md](layout-editor.md). |
| **`layoutId`** | A layout template name, `"<sizePrefix>_<name>"`; the prefix must match the tag's hardware. See [tag-sizes.md](tag-sizes.md). |
| **Commissioning** | Joining a new tag to the gateway's RF network (hardware step). Prerequisite to onboarding. See [onboarding.md](onboarding.md). |
| **Onboarding** | Assigning a commissioned placeholder tag a layout + content (software step). |
| **Placeholder tag** | A commissioned-but-unassigned tag, identified by `prCode == barcode`. |
| **G/W scan** | An on-demand gateway RF inventory (`POST /api/tag/status/check {cmd:2}`) to discover tags now. See [gateway-api.md](gateway-api.md#gateway-scan). |
| **`taskId` / `lastTaskId`** | Server-assigned per-tag push id; `lastTaskId` in the status feed is a **float-epoch since-cursor watermark**, not a task selector. |
| **`ng` / `req_only2` / `ok`** | Push lifecycle: failed / in-flight (keep polling) / delivered. See [gateway-api.md](gateway-api.md#status-lifecycle-confirmed-on-real-hardware). |
| **Desired state** | A level-triggered model: one row per tag + `is_dirty`; render at push time. See [desired-state.md](desired-state.md). |
| **Edge relay** | The cloud→device→LAN pattern: the terminal makes the gateway call on the cloud's behalf. See [esl-over-mqtt.md](esl-over-mqtt.md). |
| **Wedge / HID scan** | A scanner that enumerates as a keyboard and injects keystrokes. See [barcode-scanning.md](barcode-scanning.md). |
| **AAMVA** | The driver-license PDF417 data standard (embedded CR/LF; needs special framing). |
| **Glass image** | The backend-rendered BMP a tag physically shows; fetch via `/api/tag/image/<mac>`. |
