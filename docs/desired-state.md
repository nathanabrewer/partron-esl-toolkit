# Desired-state reconciliation

A robust way to keep tags matching their intended content, learned by replacing an
edge-triggered job queue with a **level-triggered desired-state** model.

## Why level-triggered beats a job queue

The original design was an **edge-triggered job queue** (`esl_jobs`: one row per product
change, drained by a poller). It conflated live work + retry state + audit into one
ever-growing hot table, and captured a payload at enqueue time that could be stale by push
time.

The replacement is strictly better for "make this device match this value":

- **One row per physical tag** carries its *desired state* + an `is_dirty` flag — the table
  is bounded by the fleet and never needs pruning.
- A change to the bound product/variant just **sets `is_dirty = true`** (an observer); no
  payload is captured at enqueue time.
- A push **renders the current value at push time** → idempotent, always-latest, free
  coalescing of rapid edits, no stale payloads.
- Success → `markClean` (`is_dirty = false`, `last_pushed_at = now`); any failure leaves the
  flag set so a later sweep re-converges.
- **Self-healing:** a cheap scheduled `UPDATE ... SET is_dirty = true WHERE last_pushed_at <
  last_change` repairs any drift.
- Split storage by write-frequency: **durable** flags in SQL (`is_dirty`, `dirty_at`,
  `last_pushed_at`); **ephemeral** retry counters in Redis (atomic `INCR`, TTL'd, advisory —
  a Redis outage must never fail the push path).
- **Audit is an append-only log, not a table** (one structured line per push to a log
  channel), so the live table never bloats.

## Two ways a dirty tag converges

1. **Push** — the backend dispatches a job the moment a tag is bound / re-layouted / re-pushed.
2. **Drain sweep** — a scheduled job (e.g. every 5 min) dispatches a push for every dirty
   tag, catching stragglers whose push failed while no route was up.

## A pull-style bridge contract

If a pull-style executor reconciles (e.g. the browser bridge or an on-prem agent), the
contract is:

```
GET  /esl/dirty-tags?site_id=…   → freshly-rendered payloads under a short LEASE
                                    (so two executors don't double-claim)
POST /esl/tag-status             { tag_mac, status, result, telemetry? }
                                    success → clean; failure → bump attempts, stay dirty, back off
```

This pairs naturally with the transports in [connectivity.md](connectivity.md) and the
status lifecycle in [gateway-api.md](gateway-api.md#status-lifecycle-confirmed-on-real-hardware).
A worked sketch lives in the [`sync-fleet` example](../examples/README.md).
