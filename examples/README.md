# Examples

Runnable, copy-pasteable examples that tie the [snippets](../snippets) together.

## Ready to run

| Example | Needs hardware? | What it shows |
|---|---|---|
| [`scan-format-probe/`](scan-format-probe) | **No** | Classify any scanned string (UPC/EAN/ESL-tag/command/URL) with the offline classifier. `python3 scan-format-probe/probe.py` |
| [`quickstart-curl/`](quickstart-curl) | Yes (a gateway) | Full tour: login → gateway scan → discover placeholders → preview → push → poll to `ok`. `ESL_HOST=… ./quickstart-curl/run.sh` |

```bash
# zero-setup demo:
python3 examples/scan-format-probe/probe.py
python3 examples/scan-format-probe/probe.py 036000291452 DRAWER:7 https://x.io/q
```

## Ideas worth building (PRs welcome)

Each maps to existing snippets/docs — good first contributions:

- **python-onboard-fleet** — `esl_client.py` + `onboard_tags.py` onboarding a fleet, printing
  the `ng → req_only2 → ok` transitions per tag. (See [onboarding.md](../docs/onboarding.md).)
- **label-format-gallery** — generate the three label variants (MAC-barcode / serial /
  product) for one tag via `label_format.py`, fetch each `/view/make/image/list` BMP, write
  PNGs to compare. Showcases [label-formats.md](../docs/label-formats.md).
- **layout-author** — build a layout with `build_onboarding_layout`, `export` it to the
  Designer (`:8000`), load it back, render a preview. Round-trips the
  [layout schema](../docs/layout-editor.md).
- **status-poller** — long-running cursor poller that advances `lastTaskId` and prints fleet
  deltas (battery/RSSI/result), demonstrating the watermark semantics.
- **push-one-tag** (TS) — `esl-gateway-client.ts` full push to one MAC, then poll `listTags()`
  to confirm. The canonical "hello world" for the integration surface.
- **find-on-shelf** — given a UPC, blink the tag's LED for a minute (`led(prCode, 1)`); works
  for unmanaged tags too.
- **sync-fleet** — pull the roster, diff against a desired-state table
  ([desired-state.md](../docs/desired-state.md)), push only dirty tags.
- **mock-esl-admin** — a Flask/Express mock of the `/api/*` surface so the toolkit can be
  developed without hardware. Encodes the field contract from [gateway-api.md](../docs/gateway-api.md).
- **edge-relay** — `edge-command-relay.js` wired to a real MQTT client with the `cmd/proxy`
  LAN-only guard implemented. See [esl-over-mqtt.md](../docs/esl-over-mqtt.md).
- **iot-device-sim** — a Node MQTT client using the `IotTopics` taxonomy publishing mock
  telemetry/scan events, to exercise the topic conventions without hardware.
- **label-export-to-android-xml** — consume the [label editor](../tools/label-editor)'s
  exported dp JSON and emit a `ConstraintLayout` XML stub.

> No silent shortcuts: examples that touch a tag **write to hardware**. Read each script
> before running it against a production fleet.
