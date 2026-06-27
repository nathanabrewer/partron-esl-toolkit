# Tag sizes & resolution catalog

A layout `Id` / `displaySize` prefix encodes the tag's physical size and color model. Use
the catalog to (a) validate a Layout Id against a tag's physical size, (b) pick canvas
dimensions if you render previews yourself, and (c) know whether LED/NFC calls are valid.

The machine-readable map lives in
[`snippets/python/tag_sizes.py`](../snippets/python/tag_sizes.py) — `TAG_SIZES` (prefix →
`(width, height, color)`) and `size_for("2p90c_NORMAL")`.

## Color suffixes

| Suffix | Palette |
|---|---|
| `_Nc` | mono |
| `c` | BWR / BW (black-white-red) |
| `_Yc` | BWY (yellow) |
| `_4c` | BWRY (4-color) |
| `_5c` | BWRYO (5-color) |
| `H` / `HU` | high-res |
| `V` | vertical |

## Selected resolutions (px W×H)

| Prefix | Size |
|---|---|
| `1p54c` | 152×152 |
| `2p13c` / `2p13_4c` | 250×128 |
| `2p66c` | 296×152 |
| `2p90c` / `2p90_4c` | 296×128 |
| `3p10c` | 296×168 |
| `4p20c` / `4p20_4c` | 400×300 |
| `5p83c` | 648×480 |
| `7p50c` | 640×384 |
| `7p50Hc` / `7p50H_4c` | 800×480 |
| `13p30c` / `13p30_4c` | 960×680 |

(The full ~44-row table is in `tag_sizes.py`.) The status-feed `tag_type` 2-char code (e.g.
`GA`, `BA`) encodes capability: the first char = color + LED + NFC capability, the second =
size.

> The `layoutId` **must keep a device-family prefix** (`2p13c_`, `2p90c_`, …) — the gateway
> matches a layout to a tag's hardware by that prefix. Treat the resolution numbers as
> device specs and verify against your own hardware revision.
