// esl-client.ts — framework-agnostic Electronic Shelf Label (ESL) client.
//
// Distilled from a Vue SPA helper; no framework coupling. Two halves:
//   1. The ESL *layout domain* — Rainus InforTab designer-JSON types, prInfo slot
//      metadata, e-ink palette helpers, a document factory. Pure, no I/O.
//   2. `EslClient` — a thin typed wrapper over your backend's ESL REST API.
//
// The gateway remains the source of truth for what a tag physically shows;
// everything here is editing, preview, and orchestration.

// ============================================================================
// 1. Layout domain types (observed Rainus InforTab schema; enums best-effort)
// ============================================================================

export type Rgb = [number, number, number]

export interface FontObject {
  font: string // e.g. ARIALN | ARIALN_Bold
  fontSize: number
  subFontSize?: number
  fontColor: Rgb
  productInfoId: number // -1 = static text in `name`, else prInfo slot index 0..8
  name: string // static text or sample value
  alignOption?: number // 2=center 3=right else left
  valignOption?: number // 2=middle 3=bottom else top
  lineOption?: number
  typeOption?: number
  useType?: number
  lineSpacing?: number
  newLineByWord?: boolean
  autoResize?: boolean
  autoStretch?: boolean
  minSize?: number
  minScale?: number
}

export interface BarcodeObject {
  barcodeType: string // AUTO | CODE128 | ...
  barcodeColor: Rgb
  bgColor: Rgb
  productInfoId: number
  name: string
  showText?: boolean
  alignOption?: number
}

export interface EslSection {
  sectionType: 'fontObject' | 'barcodeObject' | 'imageObject' | 'geometricalObject'
  position: [number, number, number, number] // [x1, y1, x2, y2] px
  rotation: number
  renderSeq: number
  sectionName: string
  code?: string
  symbols?: string
  fontObject?: FontObject
  barcodeObject?: BarcodeObject
  [k: string]: unknown
}

export interface EslDefinition {
  layoutId: string
  layoutType: string
  displaySize?: string
  width: number
  height: number
  bgColor: Rgb
  layoutSections: EslSection[]
  designerVersion?: string
  [k: string]: unknown
}

export interface EslLayoutTemplate {
  id: number
  name: string
  device_type: string
  style: string | null
  display_size: string | null
  width: number
  height: number
  is_active: boolean
  updated_at: string
  definition?: EslDefinition
}

/** A tag's content: positional 9-slot array, here keyed "0".."8" for editing. */
export type PrInfo = Record<string, string>

export interface TagLookup {
  exists: boolean
  same_site?: boolean
  tag_id?: number
  variant_id?: number | null
  product_name?: string | null
  variant_name?: string | null
  layout_ref?: string | null
}

export interface EslDevice {
  mac: string
  pr_code?: string | null
  gateway_layout?: string | null
  tag_type?: string | null
  battery?: number | null
  temperature?: number | null
  rssi?: number | null
  status?: string | null
  last_modified?: string | null
  on_gateway?: boolean
  managed?: boolean
  gateway_id?: number | null
  gateway_name?: string | null
  gateway_transport?: string | null
  tag_id?: number
  variant_id?: number | null
  product_name?: string | null
  variant_name?: string | null
  layout_ref?: string | null
  is_dirty?: boolean
  glass_url?: string | null // cached on-glass snapshot URL, or null
  nfc?: string | null
}

export interface EslGatewayInfo {
  id: number | null
  name: string
  transport: string
  via: string
  read_only: boolean
}

export type EslGatewayTransport = 'http_proxy' | 'kiosk_relay' | 'iot'

export interface EslGatewayRow {
  id: number
  name: string
  transport: EslGatewayTransport
  terminal_id: number | null
  terminal_name: string | null
  host: string | null
  port: number | null
  serial: string | null
  effective_serial: string | null
  effective_host: string | null
  read_only: boolean
  enabled: boolean
  last_seen_at: string | null
  notes: string | null
  tag_count: number
  roster_count: number | null
  roster_counted_at: string | null
}

export interface EslGatewayPayload {
  name: string
  transport: EslGatewayTransport
  terminal_id?: number | null
  host?: string | null
  port?: number | null
  serial?: string | null
  read_only: boolean
  enabled: boolean
  notes?: string | null
}

export interface EslGatewayTestResult {
  ok: boolean
  tags: number | null
  via: string | null
  transport: string
}

export interface IntakeLayout {
  id?: number
  ref: string
  label: string
  size?: string
  style?: string
  width?: number
  height?: number
}

export interface IntakeResult {
  ok: boolean
  mac?: string
  pr_code?: string
  via?: string
  gateway?: string
  reason?: string
}

// ============================================================================
// 2. prInfo slot metadata + presets + e-ink palette (pure, reusable)
// ============================================================================

/** Human labels for the 9 device slots — the "contract" the pusher must honor. */
export const PR_SLOTS: { id: number; label: string }[] = [
  { id: 0, label: 'Barcode / code' },
  { id: 1, label: 'Item name' },
  { id: 2, label: 'Description' },
  { id: 3, label: 'Cash price' },
  { id: 4, label: 'Sale / alt price' },
  { id: 5, label: 'Mode (Sale/Normal)' },
  { id: 6, label: 'Credit price' }, // always computed = base × (1 + non_cash_adj%)
  { id: 7, label: 'Category' },
  { id: 8, label: 'Vendor' },
]

/** Placeholder data so an unbound layout still previews like a real shelf tag. */
export const SAMPLE_PR_INFO: PrInfo = {
  '0': '012345678905', '1': 'Sample Product 24 oz', '2': '',
  '3': '$9.99', '4': '$7.49', '5': 'Sale', '6': '', '7': 'Category', '8': 'Vendor Co.',
}

/** Common Rainus tag families: type → pixel resolution. */
export const DEVICE_PRESETS: { type: string; label: string; width: number; height: number }[] = [
  { type: '1p54c', label: '1.54" — 152×152', width: 152, height: 152 },
  { type: '2p13c', label: '2.13" — 250×128', width: 250, height: 128 },
  { type: '2p90c', label: '2.90" — 296×128', width: 296, height: 128 },
  { type: '4p20c', label: '4.20" — 400×300', width: 400, height: 300 },
  { type: '5p83c', label: '5.83" — 648×480', width: 648, height: 480 },
  { type: '7p50c', label: '7.50" — 640×384', width: 640, height: 384 },
]

/** BWR e-paper shows pure black, white, and a brick red. Snap RGB to nearest ink. */
export const INK = {
  black: [0, 0, 0] as Rgb,
  white: [255, 255, 255] as Rgb,
  red: [196, 30, 30] as Rgb,
}

export function inkCss(rgb: Rgb | undefined): string {
  if (!rgb) return '#000'
  const [r, g, b] = rgb
  if (r > 140 && g < 110 && b < 110) return `rgb(${INK.red.join(',')})`
  if (r > 200 && g > 200 && b > 200) return '#fff'
  return '#000'
}

export function isRedInk(rgb: Rgb | undefined): boolean {
  return !!rgb && rgb[0] > 140 && rgb[1] < 110 && rgb[2] < 110
}

export const hAlign = (o?: number) => (o === 2 ? 'center' : o === 3 ? 'flex-end' : 'flex-start')
export const hTextAlign = (o?: number) => (o === 2 ? 'center' : o === 3 ? 'right' : 'left')
export const vAlign = (o?: number) => (o === 2 ? 'center' : o === 3 ? 'flex-end' : 'flex-start')

/**
 * Tag-MAC normalization. Gateway MACs are NOT pure hex (a MAC may contain a
 * non-hex char such as 'G'), so strip ONLY separators and uppercase — never a
 * hex-only filter, which would corrupt the value and break the roster join.
 */
export function normalizeMac(raw: string): string {
  return raw.replace(/[:-]/g, '').toUpperCase()
}

// ============================================================================
// 3. Layout document factory (build/edit InforTab designer JSON locally)
// ============================================================================

export function blankDefinition(
  layoutId: string,
  preset: { type: string; width: number; height: number },
): EslDefinition {
  return {
    layoutId,
    layoutType: 'tag',
    displaySize: preset.type,
    width: preset.width,
    height: preset.height,
    bgColor: [255, 255, 255],
    layoutSections: [
      {
        sectionType: 'fontObject',
        position: [4, 2, preset.width - 4, Math.min(34, Math.round(preset.height * 0.3))],
        rotation: 0, renderSeq: 1, sectionName: '', code: '', symbols: '',
        fontObject: {
          font: 'ARIALN_Bold', fontSize: 18, fontColor: [0, 0, 0], productInfoId: 1,
          name: 'Item name', alignOption: 0, valignOption: 0, lineOption: 1,
          typeOption: 1, useType: 0, subFontSize: 12, lineSpacing: 3,
          newLineByWord: false, autoResize: true, minSize: 10, minScale: 70, autoStretch: false,
        },
      },
    ],
  }
}

export function newSection(kind: 'fontObject' | 'barcodeObject', def: EslDefinition): EslSection {
  const seq = Math.max(0, ...def.layoutSections.map((s) => s.renderSeq ?? 0)) + 1
  const w = def.width, h = def.height
  if (kind === 'barcodeObject') {
    return {
      sectionType: 'barcodeObject',
      position: [Math.round(w * 0.1), Math.round(h * 0.55), Math.round(w * 0.9), h - 6],
      rotation: 0, renderSeq: seq, sectionName: '', code: '', symbols: '',
      barcodeObject: {
        barcodeType: 'AUTO', barcodeColor: [0, 0, 0], bgColor: [255, 255, 255],
        productInfoId: 0, name: '012345678905', showText: true, alignOption: 2,
      },
    }
  }
  return {
    sectionType: 'fontObject',
    position: [4, Math.round(h * 0.35), Math.round(w * 0.6), Math.round(h * 0.6)],
    rotation: 0, renderSeq: seq, sectionName: '', code: '', symbols: '',
    fontObject: {
      font: 'ARIALN', fontSize: 16, fontColor: [0, 0, 0], productInfoId: -1,
      name: 'Text', alignOption: 0, valignOption: 0, lineOption: 1, typeOption: 1,
      useType: 0, subFontSize: 12, lineSpacing: 3, newLineByWord: false,
      autoResize: true, minSize: 10, minScale: 70, autoStretch: false,
    },
  }
}

// ============================================================================
// 4. EslClient — typed wrapper over your backend's ESL REST API
// ============================================================================

export class ApiError extends Error {
  constructor(public status: number, message: string, public body?: unknown) {
    super(message)
    this.name = 'ApiError'
  }
}

export interface EslClientConfig {
  /** Base URL of your backend ESL API, e.g. "https://<your-backend>/api". */
  baseUrl: string
  /** Returns the current bearer token, or null/undefined for unauthenticated. */
  getToken?: () => string | null | undefined
  /** Optional active site/tenant id sent as a header (multi-tenant backends). */
  getSiteId?: () => string | number | null | undefined
  /** Header name for the site id. Default "X-Site-Id". */
  siteHeader?: string
  /** Inject a fetch implementation (Node < 18 / tests). Defaults to global fetch. */
  fetchImpl?: typeof fetch
}

export class EslClient {
  private readonly cfg: Required<Pick<EslClientConfig, 'baseUrl' | 'siteHeader'>> & EslClientConfig
  constructor(config: EslClientConfig) {
    this.cfg = { siteHeader: 'X-Site-Id', ...config, baseUrl: config.baseUrl.replace(/\/+$/, '') }
  }

  private get fetch(): typeof fetch {
    const f = this.cfg.fetchImpl ?? (globalThis as { fetch?: typeof fetch }).fetch
    if (!f) throw new Error('No fetch implementation available; pass fetchImpl in config.')
    return f
  }

  private async req<T>(path: string, opts: { method?: string; body?: unknown } = {}): Promise<T> {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (opts.body !== undefined) headers['Content-Type'] = 'application/json'
    const token = this.cfg.getToken?.()
    if (token) headers['Authorization'] = `Bearer ${token}`
    const site = this.cfg.getSiteId?.()
    if (site != null && site !== '') headers[this.cfg.siteHeader] = String(site)

    const res = await this.fetch(`${this.cfg.baseUrl}${path}`, {
      method: opts.method ?? 'GET',
      headers,
      body: opts.body === undefined ? undefined : JSON.stringify(opts.body),
    })
    const text = await res.text()
    const data = text ? JSON.parse(text) : null
    if (!res.ok) {
      throw new ApiError(res.status, (data as { message?: string })?.message ?? res.statusText, data)
    }
    return data as T
  }

  /** Fetch a binary endpoint (e.g. a tag's on-glass image) as a Blob, with auth. */
  async reqBlob(path: string, accept = 'image/*'): Promise<Blob> {
    const headers: Record<string, string> = { Accept: accept }
    const token = this.cfg.getToken?.()
    if (token) headers['Authorization'] = `Bearer ${token}`
    const site = this.cfg.getSiteId?.()
    if (site != null && site !== '') headers[this.cfg.siteHeader] = String(site)
    const res = await this.fetch(`${this.cfg.baseUrl}${path}`, { headers })
    if (!res.ok) throw new ApiError(res.status, res.statusText)
    return res.blob()
  }

  // --- layout templates (CRUD) ---
  async listLayoutTemplates(): Promise<EslLayoutTemplate[]> {
    return (await this.req<{ data: EslLayoutTemplate[] }>('/esl/layout-templates')).data
  }
  async getLayoutTemplate(id: number): Promise<EslLayoutTemplate> {
    return (await this.req<{ data: EslLayoutTemplate }>(`/esl/layout-templates/${id}`)).data
  }
  async createLayoutTemplate(definition: EslDefinition): Promise<EslLayoutTemplate> {
    return (await this.req<{ data: EslLayoutTemplate }>('/esl/layout-templates', {
      method: 'POST', body: { definition },
    })).data
  }
  async updateLayoutTemplate(id: number, definition: EslDefinition, isActive?: boolean): Promise<EslLayoutTemplate> {
    const body = isActive === undefined ? { definition } : { definition, is_active: isActive }
    return (await this.req<{ data: EslLayoutTemplate }>(`/esl/layout-templates/${id}`, { method: 'PUT', body })).data
  }
  async duplicateLayoutTemplate(id: number, name: string): Promise<EslLayoutTemplate> {
    return (await this.req<{ data: EslLayoutTemplate }>(`/esl/layout-templates/${id}/duplicate`, {
      method: 'POST', body: { name },
    })).data
  }
  async deleteLayoutTemplate(id: number): Promise<void> {
    await this.req(`/esl/layout-templates/${id}`, { method: 'DELETE' })
  }

  // --- fleet / tags ---
  /** Every tag across the site's gateways + everything bound, plus gateway info. */
  async listDevices(): Promise<{
    data: EslDevice[]
    gateways: EslGatewayInfo[]
    gateway: { reachable: boolean; count: number }
  }> {
    return this.req('/esl/devices')
  }
  /** Where does this physical tag live right now? (attach-will-move warning). */
  async lookupTag(mac: string): Promise<TagLookup> {
    return (await this.req<{ data: TagLookup }>(`/esl-tags/lookup?mac=${encodeURIComponent(mac)}`)).data
  }
  /** Closest-match tag search for an attach typeahead. */
  async searchTags(q: string): Promise<EslDevice[]> {
    return (await this.req<{ data: EslDevice[] }>(`/esl-tags/search?q=${encodeURIComponent(q)}`)).data
  }
  /** A tag's real on-glass image (gateway BMP, proxied + cached) as a Blob. */
  async tagImage(mac: string): Promise<Blob> {
    return this.reqBlob(`/esl-tags/${normalizeMac(mac)}/image`)
  }
  /** Flash a bound tag's LED ("find on shelf"). */
  async blinkTag(tagId: number): Promise<{ ok: boolean; via?: string; reason?: string }> {
    return this.req(`/esl-tags/${tagId}/blink`, { method: 'POST' })
  }
  /** Flash a tag's LED by product code — works for UNMANAGED tags (no binding). */
  async blinkByCode(prCode: string): Promise<{ ok: boolean; via?: string; reason?: string }> {
    return this.req('/esl/blink', { method: 'POST', body: { pr_code: prCode } })
  }
  /** Wipe a tag: release the binding + unassign on the gateway. */
  async wipeTag(tagId: number): Promise<{ ok: boolean; gateway_unassigned: boolean }> {
    return this.req(`/esl-tags/${tagId}/wipe`, { method: 'POST' })
  }
  /** Re-push (re-render + re-deliver) a bound tag's desired state. */
  async repushTag(tagId: number): Promise<{ ok: boolean }> {
    return this.req(`/esl-tags/${tagId}/repush`, { method: 'POST' })
  }
  /** Rendered prInfo a record would produce — drives the live designer preview. */
  async getPreviewData(recordId: number, mode?: 'sale' | 'normal'): Promise<{ pr_info: PrInfo; slots: Record<string, string> }> {
    const q = mode ? `?mode=${mode}` : ''
    return (await this.req<{ data: { pr_info: PrInfo; slots: Record<string, string> } }>(
      `/variants/${recordId}/esl-preview-data${q}`,
    )).data
  }

  // --- scan-in intake (onboarding a freshly scanned tag) ---
  async listIntakeLayouts(): Promise<IntakeLayout[]> {
    return (await this.req<{ data: IntakeLayout[] }>('/esl/layouts')).data
  }
  /** Register one scanned tag. Omit prCode for placeholder mode (code = tag's own). */
  async registerTag(p: { mac: string; pr_code?: string; layout_ref: string; gateway_id?: number }): Promise<IntakeResult> {
    const body: Record<string, unknown> = { mac: p.mac, layout_ref: p.layout_ref }
    if (p.pr_code) body.pr_code = p.pr_code
    if (p.gateway_id) body.gateway_id = p.gateway_id
    return (await this.req<{ data: IntakeResult }>('/esl/intake', { method: 'POST', body })).data
  }

  // --- gateway config (CRUD + live reachability probe) ---
  async listGateways(): Promise<EslGatewayRow[]> {
    return (await this.req<{ data: EslGatewayRow[] }>('/esl/gateways')).data
  }
  async createGateway(body: EslGatewayPayload): Promise<EslGatewayRow> {
    return (await this.req<{ data: EslGatewayRow }>('/esl/gateways', { method: 'POST', body })).data
  }
  async updateGateway(id: number, body: EslGatewayPayload): Promise<EslGatewayRow> {
    return (await this.req<{ data: EslGatewayRow }>(`/esl/gateways/${id}`, { method: 'PUT', body })).data
  }
  async deleteGateway(id: number): Promise<void> {
    await this.req(`/esl/gateways/${id}`, { method: 'DELETE' })
  }
  /** Live probe — does the gateway answer, and how many tags does it report? */
  async testGateway(id: number): Promise<EslGatewayTestResult> {
    return (await this.req<{ data: EslGatewayTestResult }>(`/esl/gateways/${id}/test`, { method: 'POST' })).data
  }
}
