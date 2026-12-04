/**
 * 判断当前是否运行在 Tauri 容器内。
 */
export function isTauri(): boolean {
  return typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window
}

/**
 * 当前运行环境的中文描述，用于界面展示。
 */
export function platformLabel(): string {
  if (isTauri()) {
    return '桌面端（Tauri）'
  }
  const userAgent = typeof navigator === 'undefined' ? '' : navigator.userAgent
  if (/Android|iPhone|iPad|iPod|HarmonyOS|Mobile/i.test(userAgent)) {
    return '移动端浏览器'
  }
  return '桌面浏览器'
}
