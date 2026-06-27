#!/usr/bin/env python3
"""Partron ESL tag size catalog: layout-prefix -> (width, height) px, optional color model.
Color: None/'BW'(BWR implicit), 'BWY', 'BWRY' (_4c), 'BWRYO' (_5c), 'N' (mono)."""
TAG_SIZES = {
    "1p30c": (144, 200, None),  "1p54c": (152, 152, None),  "1p54_Yc": (152, 152, "BWY"),
    "1p54_4c": (152, 152, "BWRY"), "1p54Hc": (200, 200, None), "1p64_4c": (168, 168, "BWRY"),
    "1p64_5c": (168, 168, "BWRYO"), "2p13c": (250, 128, None), "2p13_Yc": (250, 128, "BWY"),
    "2p13_4c": (250, 128, "BWRY"), "2p13H_4c": (296, 144, "BWRY"), "2p15c": (290, 160, None),
    "2p36_4c": (296, 168, "BWRY"), "2p36_5c": (296, 168, "BWRYO"), "2p66c": (296, 152, None),
    "2p66Hc": (360, 184, None),  "2p66H_4c": (360, 184, "BWRY"), "2p66_Yc": (296, 152, "BWY"),
    "2p66Vc": (152, 296, None),  "2p66_4c": (296, 152, "BWRY"), "2p90c": (296, 128, None),
    "2p90Hc": (384, 168, None),  "2p90H_4c": (384, 168, "BWRY"), "2p90_Yc": (296, 128, "BWY"),
    "2p90_4c": (296, 128, "BWRY"), "3p00_4c": (400, 168, "BWRY"), "3p00_5c": (400, 168, "BWRYO"),
    "3p10c": (296, 168, None),   "3p70c": (416, 240, None),  "4p20c": (400, 300, None),
    "4p20_Yc": (400, 300, "BWY"), "4p20_4c": (400, 300, "BWRY"), "4p37_4c": (512, 368, "BWRY"),
    "4p37_5c": (512, 368, "BWRYO"), "5p65c": (600, 448, None), "5p65_4c": (600, 448, "BWRY"),
    "5p65_Nc": (600, 448, "N"),  "5p83c": (648, 480, None),  "5p83_4c": (648, 480, "BWRY"),
    "5p79c": (792, 272, None),   "5p79_4c": (792, 272, "BWRY"), "5p84c": (768, 256, None),
    "7p50c": (640, 384, None),   "7p50Hc": (800, 480, None), "7p50H_4c": (800, 480, "BWRY"),
    "7p50HU_4c": (880, 528, "BWRY"), "8p14_4c": (1024, 576, "BWRY"), "9p70_4c": (960, 672, "BWRY"),
    "11p60c": (960, 640, None),  "13p30c": (960, 680, None), "13p30_4c": (960, 680, "BWRY"),
}

def size_for(layout_id_or_prefix: str):
    """Resolve a layout id ('2p90c_NORMAL') or bare prefix ('2p90c') to (w, h, color)."""
    key = layout_id_or_prefix
    if key not in TAG_SIZES:                      # try the '<prefix>_<name>' form
        for pfx in sorted(TAG_SIZES, key=len, reverse=True):
            if key.startswith(pfx):
                key = pfx; break
    return TAG_SIZES.get(key)
