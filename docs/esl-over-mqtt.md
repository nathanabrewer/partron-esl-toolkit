# ESL over MQTT — driving a LAN-only gateway from the cloud

The constraint: the ESL admin server is on the store LAN, NAT'd, unreachable from the
cloud. But an in-store terminal already holds an MQTT connection (e.g. AWS IoT Core). So
the cloud doesn't call the ESL server directly — it **publishes a command to the terminal,
which makes the LAN call on its behalf and acks the result.** The terminal is the cloud's
hands inside the store.

Key consequence: the terminal does **not** need ESL credentials baked in — the command can
carry endpoint/method/payload. Generalize this as the **edge-relay pattern** for any
LAN-only integration. (This is transport **E** in [connectivity.md](connectivity.md).)

## Topic conventions

Generalized (replace `<app>` with your own prefix; see
[`snippets/kotlin/IotTopics.kt`](../snippets/kotlin/IotTopics.kt) for a single source of
truth that mirrors your authorizer policy):

```
base          = <app>/site/<site>/terminal/<terminal>
cloud → device  <base>/cmd/#       (backend publishes via SigV4; device subscribes)
device → cloud  <base>/cmd/ack     (terminal acks, keyed by correlation id)
device → cloud  <base>/telemetry   (periodic roster/health snapshots)
device → cloud  <base>/status      (retained Last-Will presence)
```

The segment(s) after `cmd/` are the command **action**; an `ack` action is never treated
as inbound. Every command should carry an `id`; the terminal echoes it on the ack.

## The ack envelope (uniform for every command)

```json
{ "id": "<corr-id>", "action": "<action>", "ok": true, "result": { }, "ms": 142 }
```

`ok:false` carries `{ "error": "<reason>" }` instead of `result`.

## Two command patterns (ship both)

**Pattern A — generic LAN proxy (`cmd/proxy`).** One handler: "make this HTTP call on the
LAN, give me the response." Zero per-integration terminal code; covers ESL and every future
LAN integration. It is an **SSRF primitive by design** and MUST be guarded by the terminal
(the backend can't loosen these):

- LAN-only host allowlist (private ranges only; deny link-local `169.254.0.0/16` and cloud
  metadata `169.254.169.254`),
- hard-deny localhost and the terminal's own control ports,
- method allowlist, response-size cap, timeout, credential redaction in logs,
- trust model: only the SigV4 backend may publish it.

**Pattern B — typed ESL jobs (`cmd/esl/<job>`).** Self-documenting, validated, no SSRF
surface. Jobs map straight onto the admin REST API ([gateway-api.md](gateway-api.md)):

| job | payload | ESL endpoint |
|---|---|---|
| `update` | `{products:[{layoutId,prCode,prInfo[],nfc}]}` | `POST /api/product` |
| `assign` | `{tagMac,prCode,layoutId}` | `/api/tag/assign` |
| `led` | `{prCode,ledState,brightness,blinkSpeed,durationMinutes}` | `POST /api/tag/led` |
| `page` | `{prCode,pageNo}` | `POST /api/tag/page/individual` |
| `status` | `{}` | `GET /api/tag/status/<cursor>` |
| `find` | `{sku}` | `POST /api/tag/led` (blink) |

Use typed for known verbs; proxy for the long tail. Same `cmd/ack` contract, so you can
start with proxy and migrate hot paths to typed without touching the transport. Reference
handler: [`snippets/node/edge-command-relay.js`](../snippets/node/edge-command-relay.js);
publish from the backend with [`snippets/shell/publish-esl-command.sh`](../snippets/shell/publish-esl-command.sh).

## MQTT client hardening (hard-won, vendor-neutral)

From running a native AWS IoT MQTT5 client (CRT / Device SDK v2) — see
[`snippets/kotlin/IotMqttClient.kt`](../snippets/kotlin/IotMqttClient.kt) and
[`snippets/kotlin/MqttCustomAuthClient.kt`](../snippets/kotlin/MqttCustomAuthClient.kt):

- **One client per process, keyed by a stable clientId** (pin to the device serial, not a
  random uuid). Two clients with the same clientId evict each other forever
  (`SESSION_TAKEN_OVER` ping-pong); a redundant connect with the same id is a no-op.
- **Pin sockets to IPv4.** On dual-stack devices a v4 and a v6 connection with the same
  clientId mutually evict.
- **Custom (token) authorizer** = re-validated on every connect; the token rides the MQTT
  password (keep it out of logs), no client-side refresh loop.
- **Clean-session reconnect drops subscriptions** — keep a desired-subscription set and the
  last retained publish, and **re-issue both on every `onConnectionSuccess`** (off the
  callback thread, single-flight). Otherwise delivery silently dies after the first reconnect.
- Distinguish a **genuine auth rejection** (connack NOT_AUTHORIZED / BAD_USERNAME / BANNED)
  from a **transient failure** (socket/TLS/DNS/cold-Lambda) — don't latch "auth failed" on a
  streak of transient errors.
- Use a **retained Last-Will** on the status topic for presence; re-announce after reconnect.

## Cart / line-item state on a display (related pattern)

To mirror live state (e.g. a cart) to displays, prefer a **retained "state mirror"**:
publish the snapshot once, retained, keyed by entity; any number of displays subscribe.
**Load-bearing MQTT fact:** brokers only replay a retained message on an **exact-topic**
subscribe — wildcards do **not** deliver retained. So keep a small retained **index topic**
for discovery, update-in-place on each mutation, and **publish an empty retained payload to
clear** on close so no "ghost" lingers for the next subscriber.
