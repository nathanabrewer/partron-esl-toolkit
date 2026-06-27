// device-relay-client.ts — call a LAN device's HTTP API via a serial-addressed relay.
// The relay holds the network path (VPN/tailnet) and resolves serial->IP.
//   POST {relayUrl}/api/relay/device { serial, port, method, path, body }
//   -> { ok, status, data, resolved_ip, set_cookie?, location? }

export interface RelayConfig {
  relayUrl: string           // e.g. "http://<relay-host>:3001" (private internal port)
  timeoutMs?: number         // default 12000
  fetchImpl?: typeof fetch
}

export interface RelayEnvelope {
  ok: boolean
  status: number
  data?: unknown
  resolved_ip?: string
  set_cookie?: string[]
  location?: string
  error?: string
}

export class DeviceRelayClient {
  constructor(private cfg: RelayConfig) {}

  private get fetch(): typeof fetch {
    const f = this.cfg.fetchImpl ?? (globalThis as { fetch?: typeof fetch }).fetch
    if (!f) throw new Error('No fetch implementation available.')
    return f
  }

  /** Raw relay envelope (status/data/set_cookie/location for login dances etc.). */
  async relayEnvelope(args: {
    serial: string; port: number; method: string; path: string
    body?: unknown; raw_body?: string; content_type?: string
    headers?: Record<string, string>; timeout_ms?: number
  }): Promise<RelayEnvelope | null> {
    const base = this.cfg.relayUrl.replace(/\/+$/, '')
    const httpTimeout = Math.max(this.cfg.timeoutMs ?? 12000, Math.ceil((args.timeout_ms ?? 0) / 1000) * 1000 + 5000)
    const ctrl = new AbortController()
    const timer = setTimeout(() => ctrl.abort(), httpTimeout)
    try {
      const payload = Object.fromEntries(Object.entries(args).filter(([, v]) => v != null))
      const res = await this.fetch(`${base}/api/relay/device`, {
        method: 'POST', signal: ctrl.signal,
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify(payload),
      })
      if (!res.ok) return null
      return (await res.json()) as RelayEnvelope
    } catch { return null } finally { clearTimeout(timer) }
  }

  /** Decoded device body, or null on any relay/device error. NOTE: use the
   *  trailing slash on gateway list paths — relays don't follow 30x redirects. */
  async relay(serial: string, method: string, path: string, body?: unknown, port = 8080): Promise<unknown | null> {
    const env = await this.relayEnvelope({ serial, port, method, path, body })
    if (!env || env.ok === false || (env.status ?? 0) >= 400) return null
    return env.data ?? {}
  }
}
