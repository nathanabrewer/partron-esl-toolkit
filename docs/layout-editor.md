# Layout / label editor

There are two layout editors in play:

1. The vendor's **Layout Designer** (a Flask app on the gateway's `:8000`) — authoritative,
   renders the real tag bitmap server-side.
2. Our own zero-dependency **label-design canvas** ([../tools/label-editor](../tools/label-editor)) —
   a design aid / handoff tool. See [label-canvas-editor.md](label-canvas-editor.md).

This doc covers the Designer's endpoints + the layout JSON schema you build against.

> `/view/cmtool` on the main app is the **gateway network-config tool**, NOT the label
> editor. The label editor is the separate Designer at `:8000`.

## Designer endpoints

All data endpoints take `?ip=<eslServerIp>&port=<port>` — the central ESL server the
Designer renders against (default `localhost`/`80`). Round-trip with
[`snippets/shell/layout-export.sh`](../snippets/shell/layout-export.sh).

| Purpose | Method | URL |
|---|---|---|
| List layouts | GET | `server/layout?ip=&port=` → `{"ids":[...],"prinfos":[...]}` |
| Load a layout | GET | `load/<layoutId>?ip=&port=` → full layout JSON |
| Save / export a layout | POST | `export` (body = layout JSON) |
| Render preview (real) | POST | `preview` `{layoutId,prCode,prInfo,eslServerIp,eslServerPort,companyCode,layout}` → `{image:<base64 BMP>}` |
| Font list / cmap | GET | `font?ip=&port=` , `font/cmap` |
| Image library | GET | `image?layoutType=<tag>&ip=&port=` |

> **Gotcha:** `export` (and re-loading) requires `serverIp`/`serverPort` (or `ip=&port=`)
> in scope, or you get an HTTP 500. (Empirically derived — verify on your firmware.)

## Layout JSON schema

Confirmed from live `load/` responses:

```jsonc
{
  "layoutId": "2p13_4c_NORMAL",   // "<sizePrefix>_<name>" — prefix must match the tag's hardware
  "layoutType": "tag",
  "displaySize": "2.13_4",         // device display key
  "width": 250, "height": 128,     // pixels = device resolution (see tag-sizes.md)
  "bgColor": [255,255,255],        // RGB
  "designerVersion": "3.11.1", "taskId": 0,
  "rangeSections": [[top,left,bottom,right], ...],  // visible-area rects (often [])
  "layoutSections": [ <element>, ... ]
}
```

Each element:

```jsonc
{
  "sectionType": "fontObject" | "barcodeObject" | "imageObject" | "geometricalObject",
  "sectionName": "", "rotation": 0, "renderSeq": <int>,
  "position": [top, left, bottom, right],  // pixels, relative to main panel
  "code": "", "symbols": "",                // optional conditional-display expression
  "<sectionType>": { ...type-specific... }
}
```

- **fontObject:** `productInfoId`, `name` (literal/sample text), `font`, `fontSize`/`subFontSize`,
  `fontColor` (RGB), `alignOption` (1=L 2=C 3=R), `valignOption` (0=top 1=bottom),
  `typeOption` (normal/bold/italic), `useType` (0=plain, 1=delimited → `delimiter`
  COMMA/DOT/SPACE), `autoResize`, `minSize`, `minScale`, `newLineByWord`.
- **barcodeObject:** `productInfoId`, `name` (value when static), `barcodeType` (`AUTO` =
  EAN8/EAN13/ISBN family, `QR` (+`version`,`errorLevel`), or `CODE128`/`CODE39`/…),
  `showText`, `alignOption`, `barcodeColor`/`bgColor` (RGB).
- **imageObject:** `productInfoId` (or `-1` for a fixed library image), `fname`, optional
  inline `image` (base64), `keepRatio`, alignment.
- **geometricalObject:** `graphicsType` (1=Line 2=Circle 3=Square 4=RoundedRectangle),
  `outlineStyle`/`outlineThickness`/`outlineColor`, `filledColor`.

Build/edit definitions locally with the factory helpers in
[`snippets/node/esl-client.ts`](../snippets/node/esl-client.ts) (`blankDefinition`,
`newSection`, ink/alignment helpers) or
[`snippets/python/label_format.py`](../snippets/python/label_format.py)
(`build_onboarding_layout`).

## The binding model — `productInfoId` (the single most important rule)

Every text/barcode/image element carries **`productInfoId`**:

- **`productInfoId = N` (N ≥ 0)** binds the element to **PR Info slot N** of the product
  record. At render time the server substitutes that slot's value; the element's `name`
  field is only a sample/preview string.
- **`productInfoId = -1`** = **static** — the element renders its literal `name` (fixed
  text, fixed barcode digits, or a fixed library image).

So a layout = `device resolution + bgColor + an array of positioned elements`, each either
bound to a numeric PR Info slot or static. To replicate the system you only need this
mapping plus the position rectangles. (Observed bound slots across stock layouts:
`-1, 1, 2, 3, 4, 5, 7`.)

## Templates as render targets

A forward-looking generalization from production: treat a layout as
`{ data source × bindings × render target }`. A **"patch bay"** — a catalog of resolvable
values, a default slot→value map, and an optional per-layout override (`definition.slotMap`)
— lets the *same* composer drive a tag, a thermal label, a signage frame, or a report. The
device's 9–10 slot ceiling then stops being the modeling constraint; it's just one render
target's limit.

## e-ink color

Panels are typically **BWR** (black / white / brick-red) or 4/5-color e-paper. Snap
arbitrary RGB to the nearest ink for a faithful preview (see `inkCss` / `isRedInk` in
[`snippets/node/esl-client.ts`](../snippets/node/esl-client.ts)). Color suffixes in a
layout id encode the palette — see [tag-sizes.md](tag-sizes.md).
