/**
 * 格式化文件体积。
 *
 * @param size 字节数
 */
export function formatBytes(size: number): string {
  if (!size || size < 0) {
    return '0 B'
  }
  const units = ['B', 'KB', 'MB', 'GB']
  const index = Math.min(Math.floor(Math.log(size) / Math.log(1024)), units.length - 1)
  const value = size / 1024 ** index
  return `${index === 0 ? value.toFixed(0) : value.toFixed(1)} ${units[index]}`
}

/**
 * 格式化服务端返回的 ISO 时间。
 *
 * @param value ISO 时间字符串
 */
export function formatDateTime(value?: string): string {
  if (!value) {
    return '-'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  const pad = (input: number) => input.toString().padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(
    date.getMinutes()
  )}`
}

/**
 * 从完整路径中提取文件名。
 *
 * @param path 文件路径
 */
export function baseName(path: string): string {
  const segments = path.split(/[\\/]/)
  return segments[segments.length - 1] || path
}
