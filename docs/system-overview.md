# System overview

A Partron / Rainus "InforTab" ESL deployment is a few cooperating tiers:

```
Your backend ──HTTP──> ESL Admin Server  (Flask behind nginx, :80)
                           ├─ Layout Designer   (separate Flask app, :8000)
                           └─ Interface Builder (separate Flask app, :9000)
                                 │
                                 └──LAN──> Gateways / APs (e.g. <gateway-ip>:8080)
                                              └──sub-GHz / 2.4 GHz RF──> ESL e-paper tags
```

- **Admin Server (`:80`)** — the management console (a jQuery/jqGrid UI on a Flask
  backend). Owns products, tasks, tag/gateway status, settings, members. The primary
  integration surface. See [gateway-api.md](gateway-api.md).
- **Layout Designer (`:8000`)** — an in-browser HTML5-canvas label editor. Authors and
  stores **layout templates** (the visual definition of a label). Barcodes/QR and the
  final tag bitmap are rendered **server-side**. See [layout-editor.md](layout-editor.md).
- **Interface Builder (`:9000`)** — a CSV-over-FTP/SFTP bulk-ingestion / mapping-rule
  engine for product feeds. See [connectivity.md](connectivity.md).
- **Gateways / APs** — push images to tags over RF; the admin server talks to them on
  the LAN.
- **Tags** — e-paper labels. Each has a full hardware MAC + a short printed serial/barcode,
  and reports battery (coin-cell **voltage**, ~3.0–3.1 V healthy), temperature, and RSSI.

## Things to know before you integrate

- **Two API surfaces on one box.** A session-cookie admin surface (`/view/*`) and a
  JSON integration surface (`/api/*`). They overlap but differ — read
  [gateway-api.md](gateway-api.md) for the full picture and the variant gotchas.
- **The internal apps are LAN-only.** `:8000` and `:9000` are linked in the UI header
  but are typically firewalled/NAT'd off externally. Reach them on the store LAN or via
  a reverse proxy ([../tools/esl-proxy](../tools/esl-proxy)). See [connectivity.md](connectivity.md).
- **Auth is a signed Flask session cookie** (no API token, no CSRF) on the admin
  surface; HTTP Basic (or LAN-trusted) on the integration surface. Either way, the
  system is only as safe as network access to it — see [hardening.md](hardening.md).
- **i18n:** en / it / ja / ko / ru (`POST /api/language`).

## Roles & permissions

Roles carry a per-feature permission matrix (`/view/setting/role-setting`; built-in role
ids `0` and `99=admin`). Toggles exist per feature: Product, Tag, Tag Status, Sensor,
Task, Page Setting, Alias Setting, Gateway Config, Server Config, Store Config, SMTP,
Threshold, System Status, Shutdown, Edit Role, Role Setting, plus per-role `language`.
When you build your own front end, mirror these as the scopes a service account may hit.
Because there is no CSRF and one shared cookie, **all enforcement is server-side per
session** — protect the admin host at the network layer.

## Server-config knobs (`/view/setting/server-config`)

| Field | Meaning | Typical |
|---|---|---|
| `esl_server_ip` / `default_gw_ip` | ESL server + default gateway IP | — |
| `retail_server_ip` / `retail_server_port` | **upstream product/POS feed** the system pulls from | — |
| `gw_status_interval_sec` | gateway heartbeat / auto status sweep cadence | `600` |
| `time_server_poll_interval_sec` | time-sync poll | `30` |
| `tag_refresh_interval_day` | forced full tag refresh cadence | `1` |
| `tag_status_check` / `tag_status_check_day` | periodic battery/RSSI sweep | on |
| `rc_deassign` | auto-deassign tags on RC | `1` |
| `base_timeout` | push timeout | — |
| `history_period_day` | log/history retention | — |

`retail_server_ip/port` is notable: it is the system's own upstream product source — you
can alternatively integrate by *being* the retail server it pulls from. And because the
auto sweep is slow (`gw_status_interval_sec=600`), on-demand **gateway scans** matter —
see [gateway-api.md](gateway-api.md#gateway-scan).
