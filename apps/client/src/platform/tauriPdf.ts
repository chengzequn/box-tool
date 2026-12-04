import type { ImagePdfOptions } from '@/api/types'

import { baseName } from '@/utils/format'

/** 本地 Rust 通道的转换结果 */
export interface LocalPdfResult {
  outputPath: string
  pageCount: number
}

const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'bmp', 'gif']

const MIME_BY_EXTENSION: Record<string, string> = {
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
  bmp: 'image/bmp',
  gif: 'image/gif'
}

/**
 * 打开系统文件选择框选择本地图片，返回绝对路径。
 */
export async function pickLocalImages(): Promise<string[]> {
  const { open } = await import('@tauri-apps/plugin-dialog')
  const selected = await open({
    multiple: true,
    directory: false,
    title: '选择要转换的图片',
    filters: [{ name: '图片', extensions: IMAGE_EXTENSIONS }]
  })
  if (!selected) {
    return []
  }
  return Array.isArray(selected) ? selected : [selected]
}

/**
 * 打开系统保存对话框选择 PDF 输出位置。
 *
 * @param defaultName 默认文件名
 */
export async function pickPdfSavePath(defaultName = 'images.pdf'): Promise<string | null> {
  const { save } = await import('@tauri-apps/plugin-dialog')
  const target = await save({
    title: '保存 PDF',
    defaultPath: defaultName,
    filters: [{ name: 'PDF', extensions: ['pdf'] }]
  })
  return target ?? null
}

/**
 * 调用 Rust 命令在本地完成图片转 PDF。
 *
 * @param inputPaths 图片绝对路径列表，顺序即页顺序
 * @param options    页面参数
 * @param outputPath 输出 PDF 绝对路径
 */
export async function convertImagesLocally(
  inputPaths: string[],
  options: ImagePdfOptions,
  outputPath: string
): Promise<LocalPdfResult> {
  const { invoke } = await import('@tauri-apps/api/core')
  const pageCount = await invoke<number>('convert_images_to_pdf', {
    inputPaths,
    outputPath,
    options: {
      pageSize: options.pageSize,
      orientation: options.orientation,
      marginMm: options.marginMm,
      fit: options.fit
    }
  })
  return { outputPath, pageCount }
}

/**
 * 读取本地文件为 File 对象，用于本地通道失败后回落到服务端通道。
 *
 * @param path 绝对路径
 */
export async function readLocalFileAsFile(path: string): Promise<File | null> {
  try {
    const { readFile } = await import('@tauri-apps/plugin-fs')
    const bytes = await readFile(path)
    const name = baseName(path)
    const extension = name.includes('.') ? name.split('.').pop()?.toLowerCase() ?? '' : ''
    return new File([bytes], name, { type: MIME_BY_EXTENSION[extension] ?? 'application/octet-stream' })
  } catch {
    return null
  }
}
