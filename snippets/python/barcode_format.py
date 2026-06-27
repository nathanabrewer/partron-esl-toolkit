"""Classify a scanned string by symbology using length + charset + check digit.

Vendor-neutral. Returns a best-effort label; for retail the important calls are
UPC-A / EAN-13 / EAN-8 with a valid GTIN mod-10 check digit.
"""
from dataclasses import dataclass


@dataclass
class ScanFormat:
    symbology: str          # upc_a | ean_13 | ean_8 | upc_e | gtin_14 |
                            # numeric | code39 | code128 | qr_or_2d |
                            # aamva_dl | namespaced_command | unknown
    valid_check_digit: bool | None  # None = not applicable
    normalized: str         # trimmed value (GTIN left-padded to 14 when numeric)


def _gtin_check_ok(digits: str) -> bool:
    """GS1 mod-10: weight 3,1,3,1... from the right, excluding the check digit."""
    body, check = digits[:-1], digits[-1]
    total = 0
    for i, ch in enumerate(reversed(body)):
        total += int(ch) * (3 if i % 2 == 0 else 1)
    return (10 - total % 10) % 10 == int(check)


def classify(raw: str) -> ScanFormat:
    s = raw.strip()
    if not s:
        return ScanFormat("unknown", None, s)

    # Content-shape first (mirrors the source's two real discriminators).
    if s.startswith("@") or "ANSI " in s:
        return ScanFormat("aamva_dl", None, s)
    if "://" in s:                                   # a URL -> 2D territory; also keeps
        return ScanFormat("qr_or_2d", None, s)       # "https:" out of the namespaced check
    head = s.split(":", 1)[0]
    if ":" in s and head and head.isalpha():        # e.g. DRAWER:121, COUPON:X
        return ScanFormat("namespaced_command", None, s)

    if s.isdigit():
        n = len(s)
        if n in (12, 13, 8, 14):
            sym = {12: "upc_a", 13: "ean_13", 8: "ean_8", 14: "gtin_14"}[n]
            return ScanFormat(sym, _gtin_check_ok(s), s.zfill(14))
        return ScanFormat("numeric", None, s)        # e.g. internal PLU

    # Alphanumeric 1D vs long 2D blob.
    if len(s) > 40 or "\n" in s or "\r" in s:
        return ScanFormat("qr_or_2d", None, s)
    if all(c in "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%" for c in s.upper()):
        return ScanFormat("code39", None, s)
    return ScanFormat("code128", None, s)            # printable ASCII superset
