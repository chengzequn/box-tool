import { onBeforeUnmount, ref, type Ref } from 'vue'
import { ElMessage } from 'element-plus'

import { formatBytes } from '@/utils/format'

export interface QueueItem {
  key: string
  name: string
  size: number
  file: File
  /** 图片类文件的本地预览地址 */
  preview?: string
}

export interface FileQueueConfig {
  /** 允许的扩展名，小写且不带点号 */
  extensions: string[]
  maxFiles?: number
  maxFileSize?: number
  /** 类型提示文案，默认由扩展名生成 */
  typeLabel?: string
}

const PREVIEW_EXTENSIONS = ['jpg', 'jpeg', 'png', 'bmp', 'gif']

/**
 * 文件选择队列：统一处理数量/类型/体积校验、图片预览与顺序调整。
 *
 * @param config 队列约束
 */
export function useFileQueue(config: FileQueueConfig) {
  const maxFiles = config.maxFiles ?? 20
  const maxFileSize = config.maxFileSize ?? 20 * 1024 * 1024
  const typeLabel = config.typeLabel ?? config.extensions.join('/').toUpperCase()
  const items: Ref<QueueItem[]> = ref([])

  onBeforeUnmount(clear)

  /**
   * 追加文件，超出数量或校验失败时提示并跳过。
   */
  function addFiles(files: File[]) {
    for (const file of files) {
      if (items.value.length >= maxFiles) {
        ElMessage.warning(`单次最多处理 ${maxFiles} 个文件`)
        break
      }
      const reason = validate(file)
      if (reason) {
        ElMessage.error(reason)
        continue
      }
      items.value.push({
        key: buildKey(),
        name: file.name,
        size: file.size,
        file,
        preview: buildPreview(file)
      })
    }
  }

  /**
   * 清空后重新加入文件（用于"只允许单个文件"的工具）。
   */
  function replaceFiles(files: File[]) {
    clear()
    addFiles(files)
  }

  function validate(file: File): string | null {
    const extension = extensionOf(file.name)
    if (!config.extensions.includes(extension)) {
      return `${file.name} 不是支持的类型（${typeLabel}）`
    }
    if (file.size > maxFileSize) {
      return `${file.name} 超过 ${formatBytes(maxFileSize)} 限制`
    }
    return null
  }

  function move(index: number, offset: number) {
    const target = index + offset
    if (target < 0 || target >= items.value.length) {
      return
    }
    const list = items.value
    const current = list[index]
    list[index] = list[target]
    list[target] = current
  }

  function remove(index: number) {
    const [removed] = items.value.splice(index, 1)
    if (removed?.preview) {
      URL.revokeObjectURL(removed.preview)
    }
  }

  function clear() {
    items.value.forEach((item) => {
      if (item.preview) {
        URL.revokeObjectURL(item.preview)
      }
    })
    items.value = []
  }

  return { items, maxFiles, maxFileSize, addFiles, replaceFiles, move, remove, clear }
}

function extensionOf(name: string): string {
  return name.includes('.') ? name.split('.').pop()?.toLowerCase() ?? '' : ''
}

function buildPreview(file: File): string | undefined {
  return PREVIEW_EXTENSIONS.includes(extensionOf(file.name)) ? URL.createObjectURL(file) : undefined
}

function buildKey(): string {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}
