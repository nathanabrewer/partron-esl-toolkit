# Onboarding tags

Two distinct steps, easy to conflate:

## 1. Commissioning (hardware — the real prerequisite)

A brand-new tag must be **joined to this gateway's network** (network id + channel) via the
RC's assign/register mode or the USB commissioning tool. A plain "wake" only revives a tag
that is *already* a network member — it does **not** enroll a new one. Until commissioned,
a tag is simply **NOT FOUND** by the API (no scan/poll/push surfaces it).

**You never supply a MAC list.** Once on the network, the system self-reports every tag's
full MAC + serial.

## 2. Onboarding (software)

Commissioned-but-unassigned tags appear as **placeholders** — `pr_code == barcode` (the tag
self-registers with its own id as a stand-in product code). The repeatable sweep:

1. Trigger a **gateway scan** to surface freshly-woken tags
   ([gateway-api.md](gateway-api.md#gateway-scan)).
2. Read the fleet; select placeholder + reachable tags.
3. Push the onboarding layout (see [label-formats.md](label-formats.md)).
4. Poll the status feed until each reaches `ok`.

[`snippets/python/onboard_tags.py`](../snippets/python/onboard_tags.py) does exactly this
(dry-run by default; `--push --confirm` to apply and verify), on top of
[`esl_client.py`](../snippets/python/esl_client.py) and
[`label_format.py`](../snippets/python/label_format.py).

```bash
cd snippets/python
ESL_HOST=http://<gateway-ip> python3 onboard_tags.py                  # dry-run: what WOULD onboard
ESL_HOST=http://<gateway-ip> python3 onboard_tags.py --push --confirm # onboard + verify delivery
```

## Identifiers — don't mix them up

| Field (`/view/status/tag/json`) | Example | Role |
|---|---|---|
| `tag_mac` (full) | `AABBCCDDEEFF` | the real hardware MAC |
| `barcode` (short) | `2F50ABCGA` | scannable serial; also the `prCode` key |
| `pr_code` | `2F50ABCGA (1)` | product code; **placeholder when `== barcode`** |

> Quirk: the `/api/tag/status/<cursor>` feed calls the **short serial** its `tagMac`. The
> jqGrid `/view/status/tag/json` feed carries BOTH, so prefer it when you need the real MAC.
> And remember the [non-hex MAC rule](barcode-formats.md#esl-tag-barcode-anatomy) — send the
> barcode verbatim.

## The mantra

**`ok` from the push = queued, not displayed.** Confirm via the status feed (`result:ok` +
`last_modified` advanced). Keep tags awake during onboarding so `req_only2 → ok` happens
promptly.
