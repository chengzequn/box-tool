import type { DnsLookupRequest, DnsLookupResult, DnsRecordType, PortCheckRequest, PortCheckResult } from '@/api/types'
import { isTauri } from '@/platform/runtime'

/** Rust `probe_port` 返回结构 */
interface LocalPortResponse {
  host: string
  elapsedMs: number
  results: PortCheckResult['results']
}

/** Rust `dns_lookup` 返回结构 */
interface LocalDnsResponse {
  domain: string
  recordType: string
  records: string[]
  elapsedMs: number
}

/**
 * 桌面端是否支持本地探测端口（Rust std 实现）。
 */
export function supportsLocalPort(): boolean {
  return isTauri()
}

/**
 * 桌面端是否支持本地解析该记录类型（仅 A / AAAA）。
 *
 * @param recordType 记录类型
 */
export function supportsLocalDns(recordType: DnsRecordType): boolean {
  return isTauri() && (recordType === 'A' || recordType === 'AAAA')
}

/**
 * 桌面端本地 TCP 端口探测，失败或非桌面端返回 null 由调用方回落服务端。
 *
 * @param request 探测参数
 */
export async function probePortLocal(request: PortCheckRequest): Promise<PortCheckResult | null> {
  if (!isTauri()) {
    return null
  }
  try {
    const { invoke } = await import('@tauri-apps/api/core')
    const response = await invoke<LocalPortResponse>('probe_port', {
      host: request.host,
      ports: request.ports,
      timeoutMs: request.timeoutMs ?? 3000
    })
    return { host: response.host, elapsedMs: response.elapsedMs, results: response.results }
  } catch {
    return null
  }
}

/**
 * 桌面端本地 DNS 解析，失败或非桌面端返回 null 由调用方回落服务端。
 *
 * @param request 查询参数
 */
export async function dnsLookupLocal(request: DnsLookupRequest): Promise<DnsLookupResult | null> {
  if (!supportsLocalDns(request.recordType)) {
    return null
  }
  try {
    const { invoke } = await import('@tauri-apps/api/core')
    const response = await invoke<LocalDnsResponse>('dns_lookup', {
      host: request.domain,
      recordType: request.recordType
    })
    return {
      domain: response.domain,
      recordType: response.recordType,
      records: response.records,
      elapsedMs: response.elapsedMs
    }
  } catch {
    return null
  }
}
