const DEVICE_ID_STORAGE_KEY = 'box-tool-device-id'

/**
 * 获取（首次访问时生成）设备指纹，用于匿名配额计量。
 *
 * @returns 32 位以内的设备标识
 */
export function getDeviceId(): string {
  const stored = safeGetItem(DEVICE_ID_STORAGE_KEY)
  if (stored) {
    return stored
  }
  const generated = generateDeviceId()
  safeSetItem(DEVICE_ID_STORAGE_KEY, generated)
  return generated
}

function generateDeviceId(): string {
  const cryptoObject = typeof window === 'undefined' ? undefined : window.crypto
  if (cryptoObject && typeof cryptoObject.randomUUID === 'function') {
    return cryptoObject.randomUUID().replace(/-/g, '')
  }
  return `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 12)}`
}

function safeGetItem(key: string): string | null {
  try {
    return window.localStorage.getItem(key)
  } catch {
    return null
  }
}

function safeSetItem(key: string, value: string): void {
  try {
    window.localStorage.setItem(key, value)
  } catch {
    // 隐私模式下 localStorage 不可用时忽略，仅影响配额记忆
  }
}
