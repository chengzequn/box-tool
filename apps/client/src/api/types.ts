export interface CommonResult<T> {
  code: number
  msg: string
  data: T
}

export type ToolStatus = 'ENABLED' | 'COMING_SOON'

export interface ToolDefinition {
  code: string
  name: string
  categoryCode: string
  categoryName: string
  description: string
  icon: string
  /** 前端路由地址，未上线工具为空 */
  path?: string | null
  status: ToolStatus
  platforms: string[]
}

export interface QuotaInfo {
  dailyLimit: number
  used: number
  remain: number
  resetAt: string
}

export interface ConvertResult {
  taskId: string
  fileName: string
  size: number
  pageCount: number
  downloadUrl: string
  expiresAt: string
  remainQuota: number
}

export type PdfPageSize = 'A4' | 'A5' | 'LETTER' | 'AUTO'

export type PdfOrientation = 'AUTO' | 'PORTRAIT' | 'LANDSCAPE'

export type PdfImageFit = 'CONTAIN' | 'COVER'

export interface ImagePdfOptions {
  pageSize: PdfPageSize
  orientation: PdfOrientation
  /** 页边距（毫米） */
  marginMm: number
  fit: PdfImageFit
  /** 输出文件名，留空由服务端生成 */
  fileName?: string
}

/** 结果明细项，由服务端下发，前端统一渲染 */
export interface ResultDetail {
  label: string
  value: string
}

/** 产出文件的工具统一返回该结构 */
export interface ToolResult {
  taskId: string
  fileName: string
  size: number
  downloadUrl: string
  expiresAt: string
  remainQuota: number
  details: ResultDetail[]
}

export type OutputImageFormat = 'AUTO' | 'JPEG' | 'PNG'

export type WatermarkMode = 'TILE' | 'SINGLE'

export type WatermarkPosition =
  | 'TOP_LEFT'
  | 'TOP_CENTER'
  | 'TOP_RIGHT'
  | 'CENTER_LEFT'
  | 'CENTER'
  | 'CENTER_RIGHT'
  | 'BOTTOM_LEFT'
  | 'BOTTOM_CENTER'
  | 'BOTTOM_RIGHT'

export interface ImageCompressOptions {
  /** 压缩质量 10-100，仅 JPEG 生效 */
  quality: number
  format: OutputImageFormat
  fileName?: string
}

export interface ImageResizeOptions {
  /** 目标宽度，0 表示按比例由高度推导 */
  width: number
  /** 目标高度，0 表示按比例由宽度推导 */
  height: number
  keepRatio: boolean
  allowUpscale: boolean
  format: OutputImageFormat
  fileName?: string
}

export interface ImageWatermarkOptions {
  text: string
  /** 平铺铺满或单条 */
  mode: WatermarkMode
  /** 字号占图片宽度的百分比 1-20 */
  fontSizePercent: number
  /** 平铺间距，字号倍数 0.5-8 */
  spacing: number
  /** 倾斜角度 0-90，仅平铺模式生效 */
  angle: number
  color: string
  /** 不透明度 5-100 */
  opacity: number
  /** 单条模式的位置 */
  position: WatermarkPosition
  /** 单条模式的边距 */
  padding: number
  format: OutputImageFormat
  fileName?: string
}

export type PdfSplitMode = 'EVERY_PAGE' | 'RANGE'

export interface PdfMergeOptions {
  fileName?: string
}

export interface PdfSplitOptions {
  mode: PdfSplitMode
  /** 页码范围，如 1-3,5，仅 RANGE 模式生效 */
  ranges?: string
  fileName?: string
}

export interface PdfToImageOptions {
  dpi: number
  format: 'PNG' | 'JPEG'
  fileName?: string
}

export interface PortCheckRequest {
  host: string
  ports: number[]
  timeoutMs?: number
}

export interface PortResultItem {
  port: number
  open: boolean
  elapsedMs: number
  message: string
}

export interface PortCheckResult {
  host: string
  elapsedMs: number
  results: PortResultItem[]
}

export type DnsRecordType = 'A' | 'AAAA' | 'CNAME' | 'MX' | 'TXT' | 'NS'

export interface DnsLookupRequest {
  domain: string
  recordType: DnsRecordType
}

export interface DnsLookupResult {
  domain: string
  recordType: string
  records: string[]
  elapsedMs: number
}

export type ProbeMethod = 'GET' | 'HEAD'

export interface HttpProbeRequest {
  url: string
  method: ProbeMethod
  followRedirects: boolean
}

export interface RedirectHop {
  statusCode: number
  fromUrl: string
  location: string
}

export interface HttpProbeResult {
  status: number
  finalUrl: string
  elapsedMs: number
  redirects: RedirectHop[]
  headers: Record<string, string[]>
  contentType: string
  contentLength: number
}

export type BrowserTarget = 'CHROME' | 'EDGE' | 'BOTH'

export type PolicyScope = 'MACHINE' | 'USER'

export type BrowserPolicyAction = 'ALLOW' | 'REMOVE'

export interface BrowserPolicyRequest {
  /** 扩展 ID，元素内也可用逗号或空白分隔 */
  extensionIds: string[]
  browser: BrowserTarget
  scope: PolicyScope
  action: BrowserPolicyAction
  /** 允许时同时阻止白名单以外的扩展，移除时撤销该限制 */
  blockOthers: boolean
}

export interface BrowserPolicyEntry {
  browser: string
  hive: string
  keyPath: string
  allowlist: string[]
  added: string[]
  removed: string[]
  blockedOthers: boolean
}

export interface BrowserPolicyResult {
  action: string
  scope: string
  entries: BrowserPolicyEntry[]
  /** 是否通过 UAC 提权完成写入 */
  elevated: boolean
  message: string
}

export interface BrowserPolicyStatus {
  browser: string
  hive: string
  keyPath: string
  allowlist: string[]
  blocklist: string[]
}
