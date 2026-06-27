#!/usr/bin/env python3
"""Partron ESL label-format helpers (stdlib only; no vendor assets).

Two ideas, both generalized from the reverse-engineered layout schema:
  1. detect_barcode_type(value)         -> the Designer-style symbology token
  2. build_onboarding_layout(...)       -> a layout JSON dict (title + barcode-slot + text-slot)
  3. build_label_row(...)               -> the positional product row for a chosen FORMAT variant

A 'label format' is NOT a different layout: the same layout has one barcode element bound to one
PR-Info slot and one text element bound to another. The VARIANT is decided by WHICH identifier you
write into each slot (see docs/label-formats.md)."""
import re

# device resolutions (subset; see tag_sizes.py for the full catalog)
TAG_RESOLUTIONS = {
    "1p54c": (152, 152), "2p13c": (250, 128), "2p13_4c": (250, 128), "2p15c": (290, 160),
    "2p66c": (296, 152), "2p90c": (296, 128), "2p90_4c": (296, 128), "3p10c": (296, 168),
    "4p20c": (400, 300), "4p20_4c": (400, 300), "5p83c": (648, 480), "7p50c": (640, 384),
    "13p30_4c": (960, 680),
}

def detect_barcode_type(value: str) -> str:
    """Map a value to the Designer's barcode token.
    EAN8/EAN13 -> 'AUTO'; URL -> 'QR'; else -> 'CODE128'."""
    v = (value or "").strip()
    if re.match(r"^https?://", v, re.I) or v.lower().startswith(("http", "www.")):
        return "QR"
    if v.isdigit() and len(v) in (8, 12, 13):   # EAN8 / UPC-A / EAN13 family
        return "AUTO"
    return "CODE128"

def build_onboarding_layout(layout_id, display_size, prefix,
                            title="ONBOARD", title_rgb=(255, 0, 0),
                            barcode_slot=1, text_slot=2,
                            barcode_type=None, sample_barcode="0000000000",
                            sample_text="", font="ARIALN", title_font="ARIALNB"):
    """A 3-section label: static title, a barcode bound to `barcode_slot`, a text line bound to
    `text_slot`. width/height come from the resolution catalog by `prefix`."""
    if prefix not in TAG_RESOLUTIONS:
        raise ValueError(f"unknown size prefix {prefix!r}")
    w, h = TAG_RESOLUTIONS[prefix]
    bct = barcode_type or detect_barcode_type(sample_barcode)
    return {
        "layoutId": layout_id, "layoutType": "tag", "displaySize": display_size,
        "width": w, "height": h, "bgColor": [255, 255, 255],
        "overwriteMain": False, "useEmbeddedFont": False, "canvasRotate": False,
        "designerVersion": "3.11.1", "taskId": 0,
        "serverIp": "localhost", "serverPort": "80",   # REQUIRED by export/load or it 500s
        "rangeSections": [],
        "layoutSections": [
            {"sectionType": "fontObject", "sectionName": "", "rotation": 0, "renderSeq": 2,
             "position": [0, 2, h, 30], "code": "", "symbols": "",
             "fontObject": {"productInfoId": -1, "name": title, "font": title_font,
                            "fontColor": list(title_rgb), "fontSize": 24, "subFontSize": 12,
                            "alignOption": 2, "valignOption": 1, "typeOption": 1, "lineOption": 1,
                            "lineSpacing": 3, "useType": 0, "autoResize": False, "autoStretch": False,
                            "minSize": 10, "minScale": 70, "newLineByWord": False}},
            {"sectionType": "barcodeObject", "sectionName": "", "rotation": 0, "renderSeq": 3,
             "position": [14, 32, h - 14, int(w * 0.75)], "code": "", "symbols": "",
             "barcodeObject": {"productInfoId": barcode_slot, "name": sample_barcode,
                               "barcodeType": bct, "showText": True, "alignOption": 2,
                               "barcodeColor": [0, 0, 0], "bgColor": [255, 255, 255]}},
            {"sectionType": "fontObject", "sectionName": "", "rotation": 0, "renderSeq": 4,
             "position": [0, int(w * 0.78), h, w - 2], "code": "", "symbols": "",
             "fontObject": {"productInfoId": text_slot, "name": sample_text, "font": font,
                            "fontColor": [0, 0, 0], "fontSize": 14, "subFontSize": 12,
                            "alignOption": 2, "valignOption": 1, "typeOption": 1, "lineOption": 1,
                            "lineSpacing": 3, "useType": 0, "autoResize": False, "autoStretch": False,
                            "minSize": 10, "minScale": 70, "newLineByWord": False}},
        ],
    }

# the three standard onboarding/format variants (which id drives the barcode vs the caption)
FORMATS = {
    "mac_barcode": ("mac", "serial"),     # scannable MAC, serial caption
    "serial":      ("serial", "mac"),     # scannable serial, MAC caption
    "product":     ("prcode", "name"),    # scannable UPC/product code
}

def build_label_row(layout_id, *, mac="", serial="", prcode="", name="",
                    variant="serial", barcode_slot=1, text_slot=2):
    """Build the positional product row for a layout whose barcode is bound to `barcode_slot` and
    text to `text_slot`. `variant` selects which identifier feeds each slot (see FORMATS)."""
    vals = {"mac": mac, "serial": serial, "prcode": prcode or serial or mac, "name": name}
    bc_src, txt_src = FORMATS[variant]
    row = ["0", True, layout_id, vals["prcode"]] + ["" for _ in range(10)] + [""]  # idx0..14
    row[4 + barcode_slot] = vals[bc_src]   # PR Info slot N lives at index 4+N
    row[4 + text_slot]    = vals[txt_src]
    return row

if __name__ == "__main__":
    import json
    lay = build_onboarding_layout("2p13_4c_ONBOARD", "2.13_4", "2p13_4c",
                                  title="ONBOARD", barcode_type="CODE128")
    print(json.dumps(lay, indent=2)[:400], "...")
    print(build_label_row("2p13_4c_ONBOARD", mac="AABBCCDDEEFF",
                          serial="2F50ABCGA", variant="serial"))
    for v in ("0123456789012", "https://example.com/p/1", "2F50ABCGA"):
        print(f"{v!r:30} -> {detect_barcode_type(v)}")
