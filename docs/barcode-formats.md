# Barcode formats — classifying a scanned code

Once a code is captured ([barcode-scanning.md](barcode-scanning.md)), you have to decide
*what it is* before you act on it. A single scan surface carries many payload kinds — a
product UPC, an ESL tag barcode, a driver's license, a command token, a pairing QR.

> For *generating* an ESL label's barcode (the opposite direction), see
> [label-formats.md](label-formats.md).

## Classify in a fixed priority order

Cheapest / most-specific first, so an ambiguous string can't be misrouted. A good order:

1. **Pairing / provisioning blob** — a self-identifying JSON blob (e.g. carrying an
   `/exchange` URL). Parse and redeem first; it must never land in product search.
   ([`PairingQrParser.kt`](../snippets/kotlin/PairingQrParser.kt))
2. **ESL tag barcode** — matches the tag regex below.
   ([`EslTagBarcode.kt`](../snippets/kotlin/EslTagBarcode.kt))
3. **Entity / admin URL** — contains a known path token + a numeric id; trust only the id,
   treat the host as informational. ([`EntityUrlParser.kt`](../snippets/kotlin/EntityUrlParser.kt))
4. **Namespaced command token** — `PREFIX:arg` (e.g. `DRAWER:121`). A bare number is
   indistinguishable from a UPC, so **only explicitly-namespaced tokens are ever treated as
   commands.** New commands = add a prefix, no change to scan surfaces.
5. **Product code** (UPC/EAN/Code128/QR) — the fall-through; look it up.

Each classifier is a pure `String -> Result?`, so the router is a trivial ordered
`firstNonNull`. See [`ScanClassifier.kt`](../snippets/kotlin/ScanClassifier.kt) (Kotlin)
and the namespaced-command router in [`scan-dispatch.js`](../snippets/node/scan-dispatch.js).

## ESL tag barcode anatomy

The printed barcode on a tag doubles as its **address key** (`tag_mac`). It looks like
`2F50ABCGA`:

| Segment | Example | Meaning |
|---|---|---|
| prefix digit | `2` | fixed family/prefix digit |
| 6-hex tail | `F50ABC` | the unique tail of the hardware MAC |
| tag type / mode | `GA` | 1–4 char tag type/mode suffix |

**The rule that costs real debugging time: the backend keys on this barcode *verbatim*,
including the type suffix.** Do **not** hex-strip it, and do **not** expand it to the
underlying 16-hex hardware MAC. Send it exactly as scanned, trimmed. Treat the scanned code
as an **opaque key** by default; only derive the hardware MAC when a specific transport
demands it. (This is the same non-hex-MAC quirk noted in
[gateway-api.md](gateway-api.md#tag-mac-quirk).)

Detection regex (distinguishes a tag barcode from a plain UPC and from a raw 16-hex MAC):

```
^\d[0-9A-Fa-f]{6}[0-9A-Za-z]{1,4}$    plus a "must contain a letter" check
```

The letter requirement rejects pure-numeric UPCs; the `{1,4}` suffix cap rejects a 16-hex
hardware MAC.

## Symbology + check-digit validation (vendor-neutral)

For the common retail calls — UPC-A (12) / EAN-13 (13) / EAN-8 (8) / GTIN-14 (14) — classify
by length + charset + a **GS1 mod-10 check digit**; URLs / long structured blobs are
QR/PDF417; alphanumeric is Code39/Code128. A pure, dependency-free implementation is in
[`snippets/python/barcode_format.py`](../snippets/python/barcode_format.py)
(`classify(raw) -> ScanFormat{symbology, valid_check_digit, normalized}`), and ML Kit's
format constants are mapped to labels in
[`CameraScanFormat.kt`](../snippets/kotlin/CameraScanFormat.kt).

> Many production systems resolve a scan by an **exact DB lookup** and never compute a check
> digit. Symbology classification is most useful for *diagnostics* ("why didn't this scan
> resolve?") and for choosing a render symbology — see the
> [scan-format-probe tool idea](../examples/README.md).
