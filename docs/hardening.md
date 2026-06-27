# Security & hardening

ESL admin systems were designed for a trusted store LAN. Treat the following as a checklist
before any real deployment.

## Gateway / admin server

- **Change the factory-default login** (`admin` / `1234`) immediately.
- **No CSRF + a single shared session cookie** → the admin UI is only as safe as network
  access to it. Never expose the admin host directly to the internet; gate it behind
  VPN/tailnet/reverse proxy and restrict by ACL.
- **Secure FTP/SFTP and Interface-Builder credentials.** The CSV-ingestion path
  ([connectivity.md](connectivity.md), option C) uses an FTP/SFTP account whose credentials
  may be embedded in the Interface Builder's settings. Set strong, unique credentials,
  restrict the FTP service to the LAN/VPN, and don't reuse the admin password.
- **Guard the dangerous endpoints** with the role matrix: reboot/shutdown
  (`/view/system/reboot|shutdown`) and firmware upload (`/view/upgrade/gmp`).
- Enforce the [role/permission matrix](system-overview.md#roles--permissions) server-side
  for any service account.

## The MQTT / IoT edge relay

The generic LAN-proxy command (`cmd/proxy` in [esl-over-mqtt.md](esl-over-mqtt.md)) is an
**SSRF primitive by design**. The terminal (not the backend) must enforce:

- LAN-only host allowlist — private ranges only; **deny** link-local `169.254.0.0/16` and
  the cloud metadata address `169.254.169.254`.
- Hard-deny `localhost` and the terminal's own control ports.
- HTTP method allowlist, response-size cap, and a request timeout.
- Credential redaction in logs; only the authenticated (SigV4) backend may publish commands.

## This repository

This is a public repo. Before committing, scrub vendor PDFs/manuals, real credentials,
internal IPs/hostnames, customer data, and real tag MACs — see
[CONTRIBUTING.md](../CONTRIBUTING.md) for the full list and a `git diff` self-check. Real
connection details belong in a local `.env` (see [.env.example](../.env.example)), which is
git-ignored.
