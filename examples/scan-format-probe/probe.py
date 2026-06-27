#!/usr/bin/env python3
"""scan-format-probe -- paste a scanned string, see how the toolkit classifies it.

Runs with NO hardware and NO network -- it just exercises the vendor-neutral
classifier in snippets/python/barcode_format.py plus the ESL-tag-barcode rule.

Usage:
  python3 probe.py                      # run the built-in demo set
  python3 probe.py 012345678905 ...     # classify the given strings
  echo "2F50ABCGA" | python3 probe.py  # classify stdin (one per line)
"""
import os
import re
import sys

# Make snippets/python importable regardless of where you run this from.
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.normpath(os.path.join(HERE, "..", "..", "snippets", "python")))

from barcode_format import classify  # noqa: E402

# The ESL tag-barcode rule (see docs/barcode-formats.md): opaque key, never hex-strip.
_TAG_RE = re.compile(r"^\d[0-9A-Fa-f]{6}[0-9A-Za-z]{1,4}$")


def is_esl_tag(code: str) -> bool:
    s = code.strip()
    return bool(_TAG_RE.match(s)) and any(c.isalpha() for c in s)


def describe(raw: str) -> str:
    raw = raw.rstrip("\n")
    if is_esl_tag(raw):
        return f"{raw!r:32} -> esl_tag_barcode (opaque address key; do NOT hex-strip)"
    f = classify(raw)
    chk = "" if f.valid_check_digit is None else f"  check_digit={'ok' if f.valid_check_digit else 'BAD'}"
    return f"{raw!r:32} -> {f.symbology}{chk}"


DEMO = [
    "012345678905",                  # UPC-A (valid GTIN check digit)
    "0123456789012",                 # 13 digits -> EAN-13
    "2F50ABCGA",                    # an ESL tag barcode
    "DRAWER:121",                    # a namespaced command token
    "https://example.com/p/42",      # a URL -> QR/2D
    "ABC-123-XYZ",                   # alphanumeric -> Code39/128
]


def main() -> None:
    items = list(sys.argv[1:])
    if not items and not sys.stdin.isatty():
        items = [ln for ln in sys.stdin.read().splitlines() if ln.strip()]
    if not items:  # no args, no piped input -> show what the toolkit can do
        print("# no input given -- running the built-in demo set\n")
        items = DEMO
    for s in items:
        print(describe(s))


if __name__ == "__main__":
    main()
