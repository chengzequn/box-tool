import type {
  BrowserPolicyRequest,
  BrowserPolicyResult,
  BrowserPolicyStatus,
  BrowserTarget,
  PolicyScope
} from '@/api/types'
import { isTauri } from '@/platform/runtime'

/**
 * 桌面端是否支持本地读写浏览器策略（Rust 直接调 reg.exe，不依赖后端）。
 */
export function supportsLocalBrowserPolicy(): boolean {
  return isTauri()
}

/**
 * 桌面端本地查询浏览器策略，失败时抛错由调用方提示。
 *
 * @param browser 目标浏览器代码
 * @param scope   写入位置
 */
export async function browserPolicyStatusLocal(
  browser: BrowserTarget,
  scope: PolicyScope
): Promise<BrowserPolicyStatus> {
  const { invoke } = await import('@tauri-apps/api/core')
  return invoke<BrowserPolicyStatus>('browser_policy_status', { browser, scope })
}

/**
 * 桌面端本地写入 / 移除浏览器策略，必要时弹 UAC 提权，失败时抛错由调用方提示。
 *
 * @param request 写入参数
 */
export async function browserPolicyApplyLocal(request: BrowserPolicyRequest): Promise<BrowserPolicyResult> {
  const { invoke } = await import('@tauri-apps/api/core')
  return invoke<BrowserPolicyResult>('browser_policy_apply', { request })
}
