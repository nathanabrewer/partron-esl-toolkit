# Product / PR-Info data model

A "product" record binds a **layout** to a **product code** plus up to ten generic
content slots. How you send it depends on the surface ([gateway-api.md](gateway-api.md)).

## Admin surface — positional array

On `/view/update/product` a product is a **positional array** (not an object); the grid
serializes to an **array-of-arrays** POSTed verbatim. Column order is load-bearing:

| Idx | Field | Notes |
|----:|-------|-------|
| 0 | Row id | display-only, ignored on create |
| 1 | Selected | bool — only `true` rows are acted on |
| 2 | **Layout Id** | template name, e.g. `2p90c_NORMAL`; sets size + rendering. Required |
| 3 | **Product Code** | unique key / barcode the tag binds to. Required |
| 4–13 | **PR Info 0–9** | ten generic content slots |
| 14 | **NFC** | optional NFC NDEF payload/URL |

PR Info slot `N` lives at array index `4 + N`. Build rows with
[`snippets/python/label_format.py`](../snippets/python/label_format.py)'s `build_label_row`.

## Integration surface — JSON object

On `/api/product` the same data is a JSON object with `prInfo` as a positional array
(**9 slots, `prInfo[0..8]`** on this surface — a firmware hard limit):

```json
{ "taskId": -1, "priorTaskId": -1, "storeCode": "<store-code>",
  "product": [{ "layoutId": "2p90c_NORMAL", "prCode": "<code>",
                "secondCode": "<sku>", "prInfo": ["...x9"], "nfc": "" }] }
```

## The slots are generic — the layout gives them meaning

PR Info slots are **generic**. Their *semantic* meaning (which is "price", which is "name")
is a **convention defined by each layout template** — the layout decides which slot renders
where (see [layout-editor.md](layout-editor.md)). There is no cross-layout standard:
one layout may put name in slot 1 and price in slot 3; another may put the MAC in slot 1
and the barcode in slot 2. **Your integration must agree with the layout author on the
mapping; never hardcode slot meaning.** Slots can optionally be named via Alias Config
(`GET/POST /api/config/alias`; returns `[]` when unconfigured).

### A convention that works (for a retail price tag)

One codebase settled on this slot map (with a computed credit price). Adopt or adapt:

| slot | meaning |
|---|---|
| 0 | barcode / product code |
| 1 | item name |
| 2 | description |
| 3 | cash price (leading `$`) |
| 4 | sale / alt price — or non-cash price for `*_Cash_Credit` layouts |
| 5 | mode word: `Sale` \| `Normal` (templates key red/black ink off this) |
| 6 | credit price — computed = `base × (1 + non_cash_adj%)` |
| 7 | category |
| 8 | vendor |

When 9–10 slots aren't enough: pre-compose values into one slot
(`"Cash $5.00  Credit $5.25"`), use a larger-firmware tag, or move to another render
target. See the "patch bay" idea in [layout-editor.md](layout-editor.md#templates-as-render-targets).

## Confirming a write

Any write returns `{"result":"ok"}` = **queued**, not displayed. The client never assigns
task ids (`taskId:-1`); the server assigns integer per-tag `taskId`s that show up in the
status feed. Confirm delivery by polling for the `ng → req_only2 → ok` lifecycle
([gateway-api.md](gateway-api.md#status-lifecycle-confirmed-on-real-hardware)). Use
`/view/make/image/list` for an exact WYSIWYG BMP **before** committing.
