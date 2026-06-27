# Label formats — choosing what a tag shows

> **Two different "format" ideas live in this toolkit. Don't confuse them:**
> - **This doc** — how to *generate* an ESL label and pick its barcode variant.
> - [barcode-formats.md](barcode-formats.md) — how to *classify a scanned code's*
>   symbology (UPC vs EAN vs a tag barcode vs a command token).

## A "label format" is not a different layout

The key reverse-engineered insight: a label-format **variant** is decided by **which
identifier you write into each PR-Info slot — not** by editing the layout. With a layout
that has one barcode element bound to slot 1 and one text element bound to slot 2:

| Variant | barcode slot (1) gets | text slot (2) gets | Result |
|---|---|---|---|
| **MAC-barcode** | full MAC | short serial | scannable MAC + serial caption |
| **Serial / SN** | short serial | full MAC | scannable serial + MAC caption |
| **Product-barcode** | product code / UPC | name / price | scannable UPC |

This is exactly why one onboarding layout can produce three different label previews — the
only thing that changes is the order the MAC vs serial values are written into the row.
See [`snippets/python/label_format.py`](../snippets/python/label_format.py) (`FORMATS`,
`build_label_row`) and the [label-format gallery example](../examples/README.md).

## Barcode-type selection (value → symbology)

How the Designer maps a value to a `barcodeType` token (confirmed):

- EAN8 / EAN13 / ISBN → stored as `barcodeType="AUTO"`.
- `QR` keeps QR (plus `version`, `errorLevel`).
- Anything else (CODE128, CODE39, …) → that literal type.

Practical auto-detect when you build a layout:

| Value shape | Pick |
|---|---|
| 13 numeric digits | EAN13 (`AUTO`) |
| 8 numeric digits | EAN8 (`AUTO`) |
| a URL | `QR` |
| otherwise alphanumeric | `CODE128` |

`detect_barcode_type(value)` in
[`snippets/python/label_format.py`](../snippets/python/label_format.py) implements this.

## A clean onboarding label

A minimal, generalized onboarding layout (GA / 2.13" 4-color, 250×128) is three sections:

1. a **static** red title (`productInfoId: -1`),
2. a **CODE128 barcode** bound to slot 1,
3. a **text line** bound to slot 2.

`build_onboarding_layout(...)` produces exactly this as layout JSON ready to `export` to
the Designer ([layout-editor.md](layout-editor.md)). Feed it tag identifiers with
`build_label_row(...)` choosing a `variant` from the table above, then push + confirm via
[onboarding.md](onboarding.md).
