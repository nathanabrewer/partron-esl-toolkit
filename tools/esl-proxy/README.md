# esl-proxy

A small dockerized **nginx reverse proxy** that makes a behind-NAT Partron ESL box reachable
on ports you control, and **rewrites the apps' hard-coded redirects** so login works through
the proxy.

## Why you need it

The ESL box runs three services — the admin app (`:80`), the Layout Designer (`:8000`), and
the Interface Builder (`:9000`). The `:9000` app bounces login to a **hard-coded
`http://<host>:80/view/login`** with no port awareness. So if you reach the device on a
remapped port or over a tailnet, that redirect dead-ends.

This proxy terminates all three services on ports you choose and:

- rewrites every `Location:` header (the hard-coded `:80` login bounce),
- rewrites absolute URLs embedded in HTML/CSS/JS/JSON bodies (incl. `?next=...`),
- shares the session cookie across the proxy ports so `:9000` accepts your login,
- disables upstream compression (`Accept-Encoding ""`) so body rewriting works,
- uses 300 s timeouts for the slow long-polling sub-apps.

## Usage

```bash
cp .env.example .env
$EDITOR .env                       # set BACKEND_HOST + the LISTEN_* / PUBLIC_HOST you'll use
docker compose up -d --force-recreate
```

Then point your client/browser at `http://$PUBLIC_HOST:$LISTEN_WEB` (and `:LISTEN_8000` /
`:LISTEN_9000`).

## Configuration notes

- `BACKEND_HOST` — the ESL device (LAN IP, Tailscale IP, or hostname).
- `PUBLIC_HOST` + `LISTEN_*` **must equal the address clients actually use** — they're baked
  into the rewritten redirects. If clients hit `localhost:18080`, set `PUBLIC_HOST=localhost`
  and `LISTEN_WEB=18080`.
- Observed dependency: `:9000` needs `:8000` to be up.
- The config template ships one `server { }` block (the web port). Duplicate it for `:8000`
  and `:9000` — change only `listen` and the `proxy_pass`/`Host` backend port. See
  `templates/esl.conf.template`.

> Reaching an ESL admin host you don't fully control still means routing around its security
> model — read [../../docs/hardening.md](../../docs/hardening.md). Keep the proxy on a
> private network; don't expose it to the internet.
