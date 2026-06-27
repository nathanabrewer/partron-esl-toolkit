# Contributing

This is a community toolkit for working with **Partron Electronic Shelf Labels (ESL)** —
the gateway HTTP API, tag onboarding, label/layout editing, and barcode/label formats.
It's built from real-world, reverse-engineered experience. Contributions of notes,
snippets, examples, and fixes are very welcome.

## What belongs here

- ✅ Notes and docs written **in our own words** describing how the system behaves.
- ✅ Reusable helper code (Node/TS, Python, Kotlin, shell, HTML) and runnable examples.
- ✅ Generalized, vendor-neutral patterns (gateway scan, status polling, desired-state apply, barcode-format detection).

## What must NEVER be committed

This repo is public. Before you commit, scrub the following:

- ❌ **Vendor PDFs, manuals, datasheets, or any text extracted from them.** They're
  copyrighted and confidential. The `.gitignore` blocks `*.pdf` and `*_manual_*.txt`
  as a backstop — don't override it.
- ❌ **Real credentials, API keys, tokens, FTP creds, secrets.** Use placeholders.
  (The Partron factory default `admin` / `1234` may appear in docs, but always
  labelled "factory default — change it".)
- ❌ **Internal IPs, hostnames, Tailscale names, AWS account IDs/ARNs, S3 buckets,
  IoT endpoints.** Use placeholders like `GATEWAY_HOST`, `<gateway-ip>`, `IOT_ENDPOINT`.
- ❌ **Customer / store / employee names and any real product data.**
- ❌ **Real tag MACs.** Use obviously-fake examples like `2F50ABCGA` or `AABBCCDDEEFF`.

### Quick self-check before committing

```bash
# catch obvious leaks (tune the patterns for your environment)
git diff --cached | grep -nEi '(password|secret|token|api[_-]?key|192\.168\.|10\.[0-9]+\.|amazonaws|arn:aws)' \
  && echo "^^ review these before committing"
```

## Style

- Snippets should be self-contained and parameterized by env var (`GATEWAY_HOST`, etc.),
  or clearly list their dependencies.
- Prefer clarity over cleverness — this is reference material for the next developer
  (and future you).
