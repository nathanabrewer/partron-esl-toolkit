# The label-design canvas editor

[`tools/label-editor/index.html`](../tools/label-editor/index.html) is a single-file,
zero-dependency, vanilla-JS **layout canvas**. Open it in any browser — no build, no server.

## What it does

You drag/resize labeled **blocks** on a scaled device mockup; it tracks a **fold line**
(visible vs. below-the-fold zone) and exports each block's `{name, x, y, w, h, off}` as
JSON. It ships **named presets** (tidy / current / compact / blank) and a **palette** of
block kinds (image, text, price, pill, chip, qty button, label·value field). Interaction:
pointer-drag with a resize grip, optional **8-dp snapping**, a grid overlay, a zoom slider,
and `localStorage` autosave.

It is a **design aid / handoff format**, not a runtime renderer — the export is a flat array
of positioned, named rectangles that a human or agent turns into a real layout (e.g. the
Designer's [layout JSON](layout-editor.md) or an Android XML layout).

## Improvement backlog

This editor is deliberately simple and is a good place to contribute. Prioritized:

**P1 — high value, low effort**
1. **Import + named save** — paste exported JSON back to rehydrate; multiple named slots
   (autosave already exists).
2. **Undo/redo** — bounded history stack; push on drag-end/resize/add/delete; Ctrl+Z/Y.
   (The model is a plain array of plain objects, so snapshots are trivial.)
3. **Keyboard nudging** — arrows move 1 dp (Shift = snap step); Delete removes; Ctrl+D
   duplicates.
4. **Accessibility** — blocks are plain `div`s: add `role`/`tabindex`/`aria-label`, focus
   outlines, a keyboard resize path, `<label for>` on the X/Y/W/H inputs, and a non-color
   marker for the "red" off-screen signal.

**P2 — structural / reusability**
5. **Externalize the device profile + presets to JSON** so a new tag/screen size is data,
   not a code edit. *(Biggest reuse win.)*
6. **Align the export to the real layout schema** — optionally emit the
   [Designer layout JSON](layout-editor.md) (template ref, field bindings, font/anchor per
   block) so the output can feed the glass renderer directly, closing the
   design → render → preview loop.
7. **Field bindings, not just labels** — let a block declare which data field it binds to
   (price/upc/name/on-hand) from a fixed vocabulary; color/icon by binding.
8. **Modularize the inline `<script>`** into ES modules (model / render / drag / export /
   presets); replace inline `onclick=` with `addEventListener` for CSP-friendliness.

**P3 — polish**
9. Multi-select + align/distribute. 10. Snap-to-sibling guides. 11. Overlap / off-canvas
warnings. 12. A live **glass-preview pane** (~296×128 monochrome) approximating the real
tag. 13. Selectable **Partron tag-size profiles** (from #5) in the device dropdown.
