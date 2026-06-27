# Gateway / admin HTTP API

This is the reverse-engineered HTTP contract for talking to a Partron / Rainus InforTab
ESL system. **There are two surfaces** on the box, and the same task often exists on
both. Confirm which your firmware exposes — behaviors differ between generations.

| | **Admin surface** (`/view/*`) | **Integration surface** (`/api/*`) |
|---|---|---|
| Auth | signed Flask **session cookie** (`POST /view/login`) | **HTTP Basic** (or LAN-trusted/unauthenticated) |
| Body style | positional **array-of-arrays** rows | clean **JSON objects** |
| Content slots | `prInfo 0..9` (**10**) | `prInfo[0..8]` (**9**, firmware ceiling) |
| Best for | WYSIWYG preview, admin parity | service-to-service integration |

> The `prInfo` slot count (10 vs 9) and the auth model are the two things that vary most
> across firmware. Treat slot meaning as **layout-defined config**, never hardcode it.

Helper clients that wrap all of this:
[`snippets/python/esl_client.py`](../snippets/python/esl_client.py) (admin surface),
[`snippets/node/esl-gateway-client.ts`](../snippets/node/esl-gateway-client.ts) and
[`snippets/python/esl_gateway_client.py`](../snippets/python/esl_gateway_client.py) (integration surface),
plus curl recipes in [`snippets/shell/`](../snippets/shell).

---

## Auth

**Admin surface** — form login yields the session cookie; hold it like a service account,
re-login on a 302:

```
POST /view/login   id=<user>&password=<pass>&next=
→ 302 to /, Set-Cookie: session=...
```

**Integration surface** — HTTP Basic per request: `Authorization: Basic base64(user:pass)`.

Default credentials are `admin` / `1234` (**factory default — change them**; see
[hardening.md](hardening.md)).

## Health / "is a scan running?"

```
GET /api/server/time → {"unixTime": <int>, "is_started_tag_statue": <bool>}   # true while a scan runs
GET /api/status/gw   → 200 when the gateway is alive   (integration surface)
```

## Tag status / roster

Two feeds; pick by what you need:

```
# jqGrid feed — the WHOLE fleet, with BOTH the full MAC and the short barcode:
GET /view/status/tag/json?_search=false&nd=1&rows=<N>&page=1&sidx=&sord=asc
→ {"records":N,"rows":[{tag_mac, pr_code, barcode, tag_type, gw_ip, operation,
                        result, battery, temperature, rssi, tag_ver, last_modified}, ...]}

# cursor status feed — delta polling (NOTE: it labels the SHORT id `tagMac`):
GET /api/tag/status/<cursor>      # 0 = everything; pass back lastTaskId for deltas
→ {"lastTaskId": <FLOAT epoch>,   # a since-cursor WATERMARK, not a per-tag id
   "tagList":[{tagMac, prCode, tagType, taskId, gwIp, operation,
               result, battery, temperature, rssi, tagVer, last_modified}, ...]}
```

- `GET /api/tag/status` with no arg → 404; the arg is **required**.
- The path arg is a since-cursor watermark, not a task selector (`/0` and `/1` return the
  same payload). Pass `lastTaskId` (a **float epoch**) back verbatim — don't truncate to int.
- `tagList` is the whole fleet — match your tags by `tagMac`/`prCode`, not by position.
- **There is no webhook / server→you push. Everything is cursor-based polling.** Practical
  cadence: every 2–5 s while a write is outstanding, back off to ~30 s idle.

## Gateway scan

Force the gateway to inventory/refresh tags **now** instead of waiting for the slow auto
sweep. See [`snippets/shell/gateway-scan.sh`](../snippets/shell/gateway-scan.sh).

```
POST /api/tag/status/check   {"cmd": <int>, "tagList": ["<id>", ...]}
→ {"result": "ok"}                 # ACCEPTANCE (queued), NOT completion. No taskId returned.
POST /api/tag/status/check/stop    # stop an in-progress collection
```

| cmd | label | effect |
|----:|-------|--------|
| 0 | tag status check | refresh status/telemetry of the listed tags |
| 1 | battery check | refresh battery readings |
| 2 | **G/W scan** | gateway RF inventory — the "discover tags" one |

`tagList: []` with `cmd:2` = fleet-wide scan to surface newly-woken tags. The scan is
async — read results from `/api/tag/status/<cursor>` once `is_started_tag_statue` goes
false. A freshly-discovered, unassigned tag appears in **placeholder state**:
`prCode == tagMac` (it self-registers with its own id as a stand-in product code).

> Don't confuse with **gateway network discovery**: `POST /view/cmtool/gw_search` finds
> *gateways* on the network (MAC/IP/store), not tags.

## Status lifecycle (confirmed on real hardware)

| `result` | meaning | terminal? |
|---|---|---|
| `ng` | failed / tag unreachable (asleep, out of range); `last_modified` does **not** advance | terminal-fail until retried |
| `req_only2` | **in-flight** — queued at the gateway, awaiting the tag to wake; `last_modified` advances | **non-terminal — keep polling** |
| `ok` | **delivered & applied**; `last_modified` advances, `tagVer` increments | terminal-success |

Observed transition on a good push: **`ng → req_only2 → ok`** (gated by the tag waking).
**Terminal logic:** success = `result == "ok"` AND `last_modified` advanced past submit
time; failure = `result == "ng"` with an unchanged timestamp after a timeout; treat
anything else as non-terminal and keep polling. Only **one** collection/task runs at a
time. **Mantra: `ok` from a write = queued, not displayed.**

## Editing content

See [product-model.md](product-model.md) for the data model, and [label-formats.md](label-formats.md)
for choosing barcode/label variants.

**Admin surface** (positional array-of-arrays; session cookie):
```
POST   /view/update/product   [[id,sel,layoutId,prCode,prInfo0..9,nfc], ...]  → {"result":"ok"}
DELETE /view/update/product   (same shape; selected rows deleted)             → {"result":"ok"}
POST   /view/make/image/list  <single row array>  → {"data":["<base64 BMP>"]}  # WYSIWYG preview, no push
```

**Integration surface** (JSON objects; chain `taskId` → `priorTaskId`):
```
POST /api/product            {taskId:-1, priorTaskId:-1, storeCode, product:[{layoutId,prCode,secondCode,prInfo[],nfc}]}
POST /api/tag/assign         {priorTaskId, storeCode, tagList:[{tagMac, prCode}]}   # wipe = empty prCode
POST /api/tag/assign/multiple {taskId:-1, priorTaskId:-1, tagList:[{tagMac, prCodeList:[..], layoutId}]}
POST /api/tag/led            {taskId:-1, priorTaskId:-1, product:[{prCode, ledState, ledBrightness, blinkingSpeed, duration}]}
POST /api/tag/page/individual {product:[{prCode, pageNo}]}                          # flip page
GET  /api/tag/image/<mac>    → {encodedImage:<base64 BMP>, prInfo, alias}           # current on-glass image
GET  /api/layout/            → {layoutList:[{layoutId}]}   # NOTE the trailing slash (308 redirect otherwise)
```

- `storeCode` is required by `POST /api/product` (server 500s without it); resolve once
  from `GET /api/config/store` and cache.
- **Fail closed:** a 200 with neither `result:"ok"` nor a `taskId` is **not** success — a
  malformed/partial body otherwise looks "converged" when nothing was written.
- `taskId:-1` lets the gateway assign one; chain the returned id into the next call's
  `priorTaskId` (e.g. upsert product → assign tag).

### LED ("find on shelf")

`ledState` 0=OFF 1=RED 2=GREEN 3=BLUE · `ledBrightness` 0/1/2 = LOW/MID/HIGH ·
`blinkingSpeed` 0/1/2 = 1/2/3 s (always blinks) · `duration` in **minutes**. A precise
"blink for 5 seconds" = LED on, then a client-side timer turns it off. LED addresses by
`prCode`, so it works even for unmanaged tags.

## Tag MAC quirk

Gateway MACs are **not pure hex** — a MAC can contain a non-hex char (e.g. `2F50ABCGA`).
Normalize by stripping **only** separators (`:` / `-`) and upper-casing. A hex-only filter
corrupts the value and breaks the roster join. The gateway wants colonless uppercase MACs.
See [barcode-formats.md](barcode-formats.md) for tag-barcode anatomy.
