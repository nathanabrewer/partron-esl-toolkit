// esl-gateway-client.ts — direct client for a Rainus / InforTab ESL gateway.
// HTTP Basic auth; JSON in/out. Reachable only from the gateway's LAN.

export interface GatewayConfig {
  baseUrl: string            // e.g. "http://<gateway-ip>:80"
  username?: string          // default "admin"
  password?: string          // default "<password>"
  storeCode?: string         // default "<store-code>"
  timeoutMs?: number         // default 8000
  fetchImpl?: typeof fetch
}

export interface RosterTag {
  mac: string
  prCode: string
  layoutId: string | null
  tagType: string | null
  battery: number | null
  temperature: number | null
  rssi: number | null
  status: string | null
  lastModified: string | null
}

export interface ProductUpsert {
  layoutId: string | null    // must keep a device-family prefix, e.g. "2p90c_..."
  prCode: string             // product/barcode code (also the LED address)
  secondCode: string         // sku / secondary code
  prInfo: string[]           // positional 9-slot array prInfo[0..8]
  nfc?: string               // NFC NDEF URL, or "" to clear
}

/** Strip ONLY separators + uppercase — gateway MACs may contain non-hex chars. */
export const normalizeMac = (raw: string) => raw.replace(/[:-]/g, '').toUpperCase()

export class EslGatewayClient {
  private base: string
  private user: string
  private pass: string
  private store: string
  private timeoutMs: number
  private fetchImpl: typeof fetch

  constructor(cfg: GatewayConfig) {
    this.base = cfg.baseUrl.replace(/\/+$/, '')
    this.user = cfg.username ?? 'admin'
    this.pass = cfg.password ?? '<password>'
    this.store = cfg.storeCode ?? '<store-code>'
    this.timeoutMs = cfg.timeoutMs ?? 8000
    const f = cfg.fetchImpl ?? (globalThis as { fetch?: typeof fetch }).fetch
    if (!f) throw new Error('No fetch implementation available.')
    this.fetchImpl = f
  }

  private authHeader(): string {
    const token = Buffer.from(`${this.user}:${this.pass}`).toString('base64')
    return `Basic ${token}`
  }

  private async call<T = unknown>(method: string, path: string, body?: unknown, timeoutMs = this.timeoutMs): Promise<T> {
    const ctrl = new AbortController()
    const timer = setTimeout(() => ctrl.abort(), timeoutMs)
    try {
      const res = await this.fetchImpl(`${this.base}${path}`, {
        method,
        signal: ctrl.signal,
        headers: {
          Authorization: this.authHeader(),
          Accept: 'application/json',
          ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        },
        body: body === undefined ? undefined : JSON.stringify(body),
      })
      const text = await res.text()
      const data = text ? JSON.parse(text) : null
      if (!res.ok) throw new Error(`Gateway ${method} ${path} -> ${res.status}: ${text}`)
      return data as T
    } finally {
      clearTimeout(timer)
    }
  }

  /** GET /api/status/gw — is the gateway alive? */
  async status(): Promise<boolean> {
    try { await this.call('GET', '/api/status/gw'); return true } catch { return false }
  }

  /** GET /api/tag/status/0 — full roster (0 = all). Normalized rows. */
  async listTags(): Promise<RosterTag[]> {
    const data = await this.call<Record<string, unknown>>('GET', '/api/tag/status/0')
    const rows = (data?.data ?? data?.tagList ?? []) as Record<string, unknown>[]
    return (Array.isArray(rows) ? rows : [])
      .map((t) => ({
        mac: String(t.tagMac ?? t.mac ?? '').toUpperCase(),
        prCode: String(t.prCode ?? t.productCode ?? ''),
        layoutId: (t.layoutId as string) ?? null,
        tagType: (t.tagType as string) ?? null,
        battery: t.battery != null ? Number(t.battery) : null,
        temperature: (t.temperature as number) ?? null,
        rssi: (t.rssi as number) ?? null,
        status: (t.result as string) ?? (t.status as string) ?? null,
        lastModified: (t.last_modified as string) ?? null,
      }))
      .filter((t) => t.mac !== '')
  }

  /** GET /api/tag/image/<mac> — { encoded: base64 BMP, mime, prInfo }. */
  async tagImage(mac: string): Promise<{ encoded: string; mime: string; prInfo: unknown } | null> {
    try {
      const data = await this.call<Record<string, unknown>>('GET', `/api/tag/image/${mac}`, undefined, 10000)
      const b64 = data?.encodedImage as string | undefined
      if (!b64) return null
      let prInfo = data?.prInfo as unknown
      if (typeof prInfo === 'string') {
        try { prInfo = JSON.parse(prInfo.replace(/'/g, '"')) } catch { prInfo = [] }
      }
      return { encoded: b64, mime: 'image/bmp', prInfo: prInfo ?? [] }
    } catch { return null }
  }

  /**
   * POST /api/product — upsert one product. Returns the gateway taskId (chain it
   * into assignTag's priorTaskId) or null. FAILS CLOSED: a 200 with neither
   * result:"ok" nor a taskId is treated as failure.
   */
  async upsertProduct(product: ProductUpsert): Promise<string | null> {
    try {
      const data = await this.call<Record<string, unknown>>('POST', '/api/product', {
        taskId: -1, priorTaskId: -1, storeCode: this.store, product: [product],
      })
      const result = data?.result
      const task = (data?.data as Record<string, unknown>)?.taskId ?? data?.taskId
      if (result === 'error' || (result !== 'ok' && task == null)) return null
      return task == null ? '-1' : String(task)
    } catch { return null }
  }

  /** POST /api/tag/assign — bind a physical tag to a product code. */
  async assignTag(tagMac: string, prCode: string, priorTaskId: string = '-1'): Promise<boolean> {
    try {
      const data = await this.call<Record<string, unknown>>('POST', '/api/tag/assign', {
        priorTaskId: Number.isFinite(Number(priorTaskId)) ? Number(priorTaskId) : -1,
        storeCode: this.store,
        tagList: [{ tagMac: normalizeMac(tagMac), prCode }],
      })
      return (data?.result ?? 'ok') !== 'error'
    } catch { return false }
  }

  /** Wipe a tag = assign an empty prCode. */
  async wipeTag(tagMac: string): Promise<boolean> {
    return this.assignTag(tagMac, '')
  }

  /** POST /api/tag/led — flash. state 0=off 1=red 2=green 3=blue; duration in MIN. */
  async led(prCode: string, state = 1, brightness = 1, speed = 0, durationMin = 1): Promise<boolean> {
    try {
      const data = await this.call<Record<string, unknown>>('POST', '/api/tag/led', {
        taskId: -1, priorTaskId: -1,
        product: [{ prCode, ledState: state, ledBrightness: brightness, blinkingSpeed: speed, duration: durationMin }],
      })
      return (data?.result ?? 'ok') !== 'error'
    } catch { return false }
  }

  /** GET /api/layout/ — installed layoutIds. Trailing slash matters behind relays. */
  async listLayoutIds(): Promise<string[] | null> {
    try {
      const data = await this.call<Record<string, unknown>>('GET', '/api/layout/')
      const list = (data?.layoutList ?? []) as Record<string, unknown>[]
      return (Array.isArray(list) ? list : []).map((l) => String(l.layoutId)).filter(Boolean)
    } catch { return null }
  }

  /** GET /api/product — full catalog rows. */
  async products(): Promise<Record<string, unknown>[] | null> {
    try {
      const data = await this.call<Record<string, unknown>>('GET', '/api/product')
      const rows = (data?.product ?? data?.productList ?? []) as Record<string, unknown>[]
      return Array.isArray(rows) ? rows : []
    } catch { return null }
  }

  /**
   * Convenience: full push = upsertProduct then assignTag, chained on taskId.
   * Returns true only if both legs succeed.
   */
  async pushToTag(tagMac: string, product: ProductUpsert): Promise<boolean> {
    const taskId = await this.upsertProduct(product)
    if (taskId === null) return false
    return this.assignTag(tagMac, product.prCode, taskId)
  }
}
