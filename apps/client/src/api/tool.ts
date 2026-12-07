import { ElMessage } from 'element-plus'
import { isTauri } from '@/platform/runtime'
import { browserPolicyApplyLocal, browserPolicyStatusLocal } from '@/platform/tauriBrowser'
import { API_BASE, get, post, postForm } from './client'
import type {
  BrowserPolicyRequest,
  BrowserPolicyResult,
  BrowserPolicyStatus,
  BrowserTarget,
  ConvertResult,
  DnsLookupRequest,
  DnsLookupResult,
  HttpProbeRequest,
  HttpProbeResult,
  ImageCompressOptions,
  ImagePdfOptions,
  ImageResizeOptions,
  ImageWatermarkOptions,
  PdfMergeOptions,
  PdfSplitOptions,
  PdfToImageOptions,
  PolicyScope,
  PortCheckRequest,
  PortCheckResult,
  QuotaInfo,
  ToolDefinition,
  ToolResult
} from './types'

const API_PREFIX = '/app-api'

/** 拉取工具目录 */
export function fetchCatalog(): Promise<ToolDefinition[]> {
  return get<ToolDefinition[]>('/tool/catalog')
}

/** 查询配额 */
export function fetchQuota(toolCode = 'image-to-pdf'): Promise<QuotaInfo> {
  return get<QuotaInfo>('/tool/quota', { toolCode })
}

/** 服务端可用性探测 */
export function checkServerHealth(): Promise<{ status: string; app: string; time: string }> {
  return get<{ status: string; app: string; time: string }>('/tool/health')
}

/**
 * 组装文件上传表单。
 *
 * @param files   待上传文件
 * @param options 工具参数，序列化后作为 options 字段提交
 */
function buildForm(files: File[], options?: unknown): FormData {
  const form = new FormData()
  files.forEach((file) => form.append('files', file, file.name))
  if (options !== undefined) {
    form.append('options', JSON.stringify(options))
  }
  return form
}

/** 上传图片并由服务端转换为 PDF */
export function convertImagesToPdf(files: File[], options: ImagePdfOptions): Promise<ConvertResult> {
  return postForm<ConvertResult>('/tool/image-to-pdf', buildForm(files, options))
}

/** 压缩图片 */
export function compressImages(files: File[], options: ImageCompressOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/image-compress', buildForm(files, options))
}

/** 调整图片尺寸 */
export function resizeImages(files: File[], options: ImageResizeOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/image-resize', buildForm(files, options))
}

/** 给图片加水印 */
export function watermarkImages(files: File[], options: ImageWatermarkOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/image-watermark', buildForm(files, options))
}

/** 合并 PDF */
export function mergePdfs(files: File[], options: PdfMergeOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/pdf-merge', buildForm(files, options))
}

/** 拆分 PDF */
export function splitPdf(file: File, options: PdfSplitOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/pdf-split', buildForm([file], options))
}

/** PDF 转图片 */
export function pdfToImages(file: File, options: PdfToImageOptions): Promise<ToolResult> {
  return postForm<ToolResult>('/tool/pdf-to-image', buildForm([file], options))
}

/** 端口检测 */
export function checkPorts(request: PortCheckRequest): Promise<PortCheckResult> {
  return post<PortCheckResult>('/tool/port-check', request)
}

/** DNS 查询 */
export function lookupDns(request: DnsLookupRequest): Promise<DnsLookupResult> {
  return post<DnsLookupResult>('/tool/dns-lookup', request)
}

/** HTTP 探测 */
export function probeHttp(request: HttpProbeRequest): Promise<HttpProbeResult> {
  return post<HttpProbeResult>('/tool/http-probe', request)
}

/**
 * 写入或移除浏览器扩展信任策略。
 *
 * 桌面端由 Rust 直接调 reg.exe 完成（含 UAC 提权），Web 端才请求服务端。
 */
export function applyBrowserExtTrust(request: BrowserPolicyRequest): Promise<BrowserPolicyResult> {
  if (isTauri()) {
    return browserPolicyApplyLocal(request).catch((error: unknown) => {
      ElMessage.error(resolveLocalMessage(error))
      throw error
    })
  }
  return post<BrowserPolicyResult>('/tool/browser-ext-trust', request)
}

/**
 * 查询浏览器扩展信任策略现状。
 *
 * 桌面端由 Rust 直接读注册表，Web 端才请求服务端。
 */
export function fetchBrowserExtTrustStatus(
  browser: BrowserTarget,
  scope: PolicyScope
): Promise<BrowserPolicyStatus> {
  if (isTauri()) {
    return browserPolicyStatusLocal(browser, scope).catch((error: unknown) => {
      ElMessage.error(resolveLocalMessage(error))
      throw error
    })
  }
  return get<BrowserPolicyStatus>('/tool/browser-ext-trust/status', { browser, scope })
}

/**
 * 归一化桌面端本地通道的报错文案（与 axios 拦截器的提示行为对齐）。
 *
 * @param error Rust invoke 返回的错误，通常是字符串
 */
function resolveLocalMessage(error: unknown): string {
  if (typeof error === 'string' && error.trim()) {
    return error
  }
  if (error instanceof Error && error.message) {
    return error.message
  }
  return '本地操作失败，请重试'
}

/**
 * 把服务端返回的相对下载地址转换为可访问地址。
 *
 * @param downloadUrl 形如 /app-api/tool/download/xxx
 */
export function resolveDownloadUrl(downloadUrl: string): string {
  const normalized = downloadUrl.startsWith(API_PREFIX) ? downloadUrl.slice(API_PREFIX.length) : downloadUrl
  return `${API_BASE}${normalized}`
}

/**
 * 下载产物（先取 blob，兼容附件响应头与中文文件名）。
 *
 * @param downloadUrl 服务端返回的下载地址
 * @param fileName    保存的文件名
 */
export async function downloadResultFile(downloadUrl: string, fileName: string): Promise<void> {
  const response = await fetch(resolveDownloadUrl(downloadUrl))
  if (!response.ok) {
    throw new Error(`HTTP ${response.status}`)
  }
  const blob = await response.blob()
  const objectUrl = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = fileName
  link.click()
  URL.revokeObjectURL(objectUrl)
}
