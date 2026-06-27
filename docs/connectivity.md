# Connectivity — reaching a gateway behind store NAT

ESL gateways sit on the store LAN, behind NAT/firewalls; your backend is usually in the
cloud. **Direction matters.** The design goal is almost always: *never require an inbound
route to the gateway.* Here is the menu of approaches, best → most constrained, with when
to use each.

## A. Direct HTTP to the admin/integration API (real-time)

Log in, hold the cookie (or HTTP Basic), call the editing endpoints
([gateway-api.md](gateway-api.md)). Gives live previews. Requires reachability (VPN, reverse
tunnel, port-forward, DMZ, or the reverse proxy below). **Best for setup, diagnostics, and
LED-find.**

## B. Reverse proxy (reach LAN-only ports through ports you control)

The box runs three services (`:80`, `:8000`, `:9000`) and `:9000` bounces login to a
hard-coded `:80` URL — so if you reach the device on a remapped port or over a tailnet, that
redirect dead-ends. A small **nginx reverse proxy** terminates all three on ports you choose
and **rewrites every `Location:` header and embedded absolute URL**, sharing the session
cookie across proxy ports. Ship it: [../tools/esl-proxy](../tools/esl-proxy).

## C. FTP/NAS drop (NAT-friendly batch) — the standard answer for NAT'd stores

Configure NAS-FTP Config; your backend writes a product CSV/Excel to a rendezvous FTP
directory and the admin server **pulls** it on a schedule (`uploadTime`), mapping the same
columns as [product-model.md](product-model.md). No inbound connection to the store.
Trade-off: batch latency, no live preview, results only via `/view/upload/error/<task_id>`.

## D. Device relay (tunnel each call through something already on the LAN)

Tunnel each gateway call through a relay service that already holds the LAN/tailnet path.
Address the device by **stable serial** (the relay resolves serial → current IP):

```
POST {relayUrl}/api/relay/device { serial, port, method, path, body }
  → { ok, status, data, resolved_ip }
```

Security can be the **network** (relay on a private internal port) instead of a token; a
port allowlist bounds blast radius. **Gotchas:** the relay typically doesn't follow
redirects, so request `/api/layout/` *with* the trailing slash; a relay `{ok:false,
status:502}` means "relay couldn't reach device:port", not a device response. Client:
[`snippets/node/device-relay-client.ts`](../snippets/node/device-relay-client.ts).

## E. IoT publish (the cloud→edge production path)

Publish a command to the device's MQTT topic; the device — already holding an *outbound*
broker connection — relays to its local gateway and acks. **Zero inbound route.** This is
the cleanest pattern at scale. Full treatment: [esl-over-mqtt.md](esl-over-mqtt.md).

Reads without a route: have the device **push** a roster snapshot periodically (telemetry)
and an image-on-change; serve the fleet view from the stored copy, falling back to a live
pull only when stale. The device is the only party that can reach the gateway — so let it push.

## F. Browser-extension bridge (reverse tunnel via a browser already open on a store PC)

When the cloud can't reach the LAN but a browser on a store PC can: a **Chrome extension
(MV3 service worker)** polls the backend for queued jobs, executes them against the local
gateway from inside the LAN, and reports results back.

- `chrome.alarms` poll loop (~5 s) → `GET {backend}/api/esl/pending-jobs` with a Bearer token.
- Backend **atomically claims** jobs so concurrent instances don't double-execute.
- Worker calls the gateway directly (HTTP Basic), branching on `job.type`; reports to
  `POST {backend}/api/esl/job-status`. Backend retries up to N then `failed_permanent`.

This is the generalizable "poll → execute-locally → report" bridge for any cloud→LAN device.
The IoT-publish transport (E) is its evolution once the device itself can subscribe.

---

> There is **no published webhook / message bus** on the gateway itself; its status is
> **pull-only**. Whatever transport you choose, reconcile desired vs. actual with the
> level-triggered model in [desired-state.md](desired-state.md).
