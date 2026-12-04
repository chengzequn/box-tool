<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowDown, ArrowUp, Delete, Download, FolderOpened, Picture } from '@element-plus/icons-vue'

import { convertImagesToPdf, resolveDownloadUrl } from '@/api/tool'
import type { ConvertResult, ImagePdfOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import { isTauri } from '@/platform/runtime'
import {
  convertImagesLocally,
  pickLocalImages,
  pickPdfSavePath,
  readLocalFileAsFile,
  type LocalPdfResult
} from '@/platform/tauriPdf'
import { useAppStore } from '@/stores/app'
import { baseName, formatBytes, formatDateTime } from '@/utils/format'

interface SelectedImage {
  key: string
  name: string
  size: number
  file?: File
  path?: string
  preview?: string
}

const MAX_FILES = 20
const MAX_FILE_SIZE = 20 * 1024 * 1024
const ALLOWED_EXTENSIONS = ['jpg', 'jpeg', 'png', 'bmp', 'gif']

const store = useAppStore()
const desktop = isTauri()

const options = ref<ImagePdfOptions>({
  pageSize: 'A4',
  orientation: 'AUTO',
  marginMm: 10,
  fit: 'CONTAIN',
  fileName: ''
})

const selected = ref<SelectedImage[]>([])
const converting = ref(false)
const result = ref<ConvertResult | null>(null)
const localResult = ref<LocalPdfResult | null>(null)

onBeforeUnmount(() => {
  releasePreviews()
})

/**
 * 追加浏览器上传的图片（会清空本地路径来源，避免混合来源）。
 */
function addFiles(files: File[]) {
  if (selected.value.some((item) => item.path)) {
    clearAll()
  }
  for (const file of files) {
    if (selected.value.length >= MAX_FILES) {
      ElMessage.warning(`单次最多 ${MAX_FILES} 张图片`)
      break
    }
    const invalidReason = validateFile(file)
    if (invalidReason) {
      ElMessage.error(invalidReason)
      continue
    }
    selected.value.push({
      key: buildKey(),
      name: file.name,
      size: file.size,
      file,
      preview: URL.createObjectURL(file)
    })
  }
  result.value = null
}

/**
 * 桌面端选择本地图片路径。
 */
async function chooseLocalImages() {
  const paths = await pickLocalImages()
  if (paths.length === 0) {
    return
  }
  if (selected.value.some((item) => item.file)) {
    clearAll()
  }
  const remain = MAX_FILES - selected.value.length
  if (paths.length > remain) {
    ElMessage.warning(`单次最多 ${MAX_FILES} 张图片，已保留前 ${remain} 张`)
  }
  paths.slice(0, remain).forEach((path) => {
    selected.value.push({ key: buildKey(), name: baseName(path), size: 0, path })
  })
  result.value = null
}

function validateFile(file: File): string | null {
  const extension = file.name.includes('.') ? file.name.split('.').pop()?.toLowerCase() ?? '' : ''
  if (!ALLOWED_EXTENSIONS.includes(extension)) {
    return `${file.name} 不是支持的图片格式`
  }
  if (file.size > MAX_FILE_SIZE) {
    return `${file.name} 超过 ${formatBytes(MAX_FILE_SIZE)} 限制`
  }
  return null
}

function move(index: number, offset: number) {
  const target = index + offset
  if (target < 0 || target >= selected.value.length) {
    return
  }
  const list = selected.value
  ;[list[index], list[target]] = [list[target], list[index]]
}

function remove(index: number) {
  const [removed] = selected.value.splice(index, 1)
  if (removed?.preview) {
    URL.revokeObjectURL(removed.preview)
  }
}

function clearAll() {
  releasePreviews()
  selected.value = []
}

function releasePreviews() {
  selected.value.forEach((item) => {
    if (item.preview) {
      URL.revokeObjectURL(item.preview)
    }
  })
}

function buildKey(): string {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function buildDefaultName(): string {
  const raw = options.value.fileName?.trim()
  if (raw) {
    return raw.toLowerCase().endsWith('.pdf') ? raw : `${raw}.pdf`
  }
  return `images-${Date.now()}.pdf`
}

/**
 * 执行转换：桌面端优先本地 Rust 处理，失败或非桌面端走服务端接口。
 */
async function handleConvert() {
  if (selected.value.length === 0) {
    return
  }
  converting.value = true
  result.value = null
  localResult.value = null
  try {
    const paths = selected.value.map((item) => item.path).filter((path): path is string => !!path)
    if (desktop && paths.length === selected.value.length) {
      await convertByLocal(paths)
      return
    }
    const files = selected.value.map((item) => item.file).filter((file): file is File => !!file)
    if (files.length !== selected.value.length) {
      ElMessage.error('请统一使用本地选择或上传，避免混合来源')
      return
    }
    await convertByServer(files)
  } finally {
    converting.value = false
  }
}

/**
 * 本地通道：选择保存位置后由 Rust 直接生成 PDF。
 */
async function convertByLocal(paths: string[]) {
  const target = await pickPdfSavePath(buildDefaultName())
  if (!target) {
    return
  }
  try {
    localResult.value = await convertImagesLocally(paths, options.value, target)
    ElMessage.success(`已在本地生成 PDF，共 ${localResult.value.pageCount} 页`)
  } catch (error) {
    ElMessage.warning('本地转换失败，正在回落到服务端处理…')
    const fallbackSucceeded = await convertByServerWithLocalPaths(paths)
    if (!fallbackSucceeded) {
      ElMessage.error(`本地转换失败：${extractErrorMessage(error)}`)
    }
  }
}

/**
 * 本地失败回落：读取本地字节后上传服务端。
 */
async function convertByServerWithLocalPaths(paths: string[]): Promise<boolean> {
  try {
    const files = await Promise.all(paths.map((path) => readLocalFileAsFile(path)))
    if (files.some((file) => !file)) {
      return false
    }
    await convertByServer(files as File[])
    return true
  } catch {
    return false
  }
}

/**
 * 服务端通道：上传图片并生成下载链接。
 */
async function convertByServer(files: File[]) {
  const data = await convertImagesToPdf(files, { ...options.value, fileName: options.value.fileName || undefined })
  result.value = data
  store.syncRemainQuota(data.remainQuota)
  await store.loadQuota()
  ElMessage.success(`转换完成，共 ${data.pageCount} 页`)
}

/**
 * 下载服务端生成的 PDF（先取 blob，兼容附件响应头）。
 */
async function downloadResult() {
  if (!result.value) {
    return
  }
  try {
    const response = await fetch(resolveDownloadUrl(result.value.downloadUrl))
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`)
    }
    const blob = await response.blob()
    const objectUrl = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = result.value.fileName
    link.click()
    URL.revokeObjectURL(objectUrl)
  } catch {
    ElMessage.error('下载失败，请重新转换后再试')
  }
}

function extractErrorMessage(error: unknown): string {
  if (error instanceof Error) {
    return error.message
  }
  return typeof error === 'string' ? error : '未知错误'
}
</script>

<template>
  <div class="page">
    <header class="page__header page__header--row">
      <div>
        <h1 class="page__title">图片转 PDF</h1>
        <p class="page__desc">
          最多 {{ MAX_FILES }} 张图片、单张不超过 {{ formatBytes(MAX_FILE_SIZE) }}；顺序即 PDF 页顺序。
        </p>
      </div>
      <el-tag :type="desktop ? 'success' : 'info'" effect="plain" round>
        {{ desktop ? '桌面端 · 本地优先' : '网页端 · 服务端处理' }}
      </el-tag>
    </header>

    <div class="workspace">
      <section class="workspace__left box-card">
        <FileDropzone v-if="!desktop" :disabled="converting" @select="addFiles" />
        <div v-else class="local-picker">
          <el-button type="primary" size="large" :icon="FolderOpened" :disabled="converting" @click="chooseLocalImages">
            选择本地图片
          </el-button>
          <span class="text-secondary">本地处理不经过服务器，速度更快；也可直接拖拽文件到窗口</span>
        </div>

        <div v-if="selected.length" class="selected">
          <div class="selected__header">
            <span>已选 {{ selected.length }} 张</span>
            <el-button link type="danger" @click="clearAll">清空</el-button>
          </div>
          <ul class="selected__list">
            <li v-for="(item, index) in selected" :key="item.key" class="selected__item">
              <span class="selected__index">{{ index + 1 }}</span>
              <img v-if="item.preview" class="selected__thumb" :src="item.preview" alt="" />
              <span v-else class="selected__thumb selected__thumb--icon">
                <el-icon :size="18"><Picture /></el-icon>
              </span>
              <div class="selected__meta">
                <span class="selected__name" :title="item.name">{{ item.name }}</span>
                <span class="selected__size">{{ item.size ? formatBytes(item.size) : '本地文件' }}</span>
              </div>
              <div class="selected__actions">
                <el-button link :icon="ArrowUp" :disabled="index === 0" @click="move(index, -1)" />
                <el-button link :icon="ArrowDown" :disabled="index === selected.length - 1" @click="move(index, 1)" />
                <el-button link type="danger" :icon="Delete" @click="remove(index)" />
              </div>
            </li>
          </ul>
        </div>

        <el-empty v-else description="还没有选择图片" :image-size="80" />
      </section>

      <section class="workspace__right box-card">
        <h2 class="panel-title">输出设置</h2>
        <el-form label-position="top" class="settings">
          <el-form-item label="页尺寸">
            <el-radio-group v-model="options.pageSize">
              <el-radio-button value="A4">A4</el-radio-button>
              <el-radio-button value="A5">A5</el-radio-button>
              <el-radio-button value="LETTER">Letter</el-radio-button>
              <el-radio-button value="AUTO">按图片</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="页面方向">
            <el-radio-group v-model="options.orientation">
              <el-radio-button value="AUTO">自动</el-radio-button>
              <el-radio-button value="PORTRAIT">纵向</el-radio-button>
              <el-radio-button value="LANDSCAPE">横向</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="图片适应">
            <el-radio-group v-model="options.fit">
              <el-radio-button value="CONTAIN">完整显示</el-radio-button>
              <el-radio-button value="COVER">铺满裁切</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="页边距（毫米）">
            <el-slider v-model="options.marginMm" :min="0" :max="50" :step="1" show-input />
          </el-form-item>
          <el-form-item label="输出文件名">
            <el-input v-model="options.fileName" placeholder="留空自动生成" clearable />
          </el-form-item>
        </el-form>

        <el-button
          class="convert-button"
          type="primary"
          size="large"
          :loading="converting"
          :disabled="selected.length === 0"
          @click="handleConvert"
        >
          {{ converting ? '转换中…' : '开始转换' }}
        </el-button>

        <el-alert
          v-if="!desktop && !store.serverOnline"
          class="server-alert"
          type="warning"
          :closable="false"
          show-icon
          title="服务端未连接，请先启动后端（默认端口 48080）"
        />

        <div v-if="localResult" class="result result--local">
          <el-result icon="success" title="本地生成成功" :sub-title="`共 ${localResult.pageCount} 页`">
            <template #extra>
              <span class="text-secondary result__path">{{ localResult.outputPath }}</span>
            </template>
          </el-result>
        </div>

        <div v-if="result" class="result">
          <div class="result__title">转换完成</div>
          <dl class="result__list">
            <div><dt>文件名</dt><dd>{{ result.fileName }}</dd></div>
            <div><dt>页数</dt><dd>{{ result.pageCount }}</dd></div>
            <div><dt>体积</dt><dd>{{ formatBytes(result.size) }}</dd></div>
            <div><dt>过期时间</dt><dd>{{ formatDateTime(result.expiresAt) }}</dd></div>
            <div><dt>剩余次数</dt><dd>{{ result.remainQuota }}</dd></div>
          </dl>
          <el-button type="primary" :icon="Download" @click="downloadResult">下载 PDF</el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.page__header--row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.workspace {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 16px;
  align-items: start;
}

.local-picker {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 30px 18px;
  border: 1.5px dashed rgba(61, 107, 255, 0.32);
  border-radius: $radius-lg;
  background: rgba(61, 107, 255, 0.03);
  text-align: center;
  font-size: 12px;
}

.selected {
  margin-top: 18px;

  &__header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    font-size: 12.5px;
    color: $text-secondary;
    margin-bottom: 10px;
  }

  &__list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    margin: 0;
    padding: 0;
    list-style: none;
    max-height: 420px;
    overflow-y: auto;
  }

  &__item {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 10px;
    border: 1px solid $border-color;
    border-radius: $radius-md;
    background: #fbfcff;
  }

  &__index {
    width: 20px;
    font-size: 12px;
    color: $text-secondary;
    text-align: center;
  }

  &__thumb {
    width: 46px;
    height: 46px;
    flex: 0 0 46px;
    border-radius: 8px;
    object-fit: cover;
    background: #eef1f8;

    &--icon {
      display: flex;
      align-items: center;
      justify-content: center;
      color: $text-secondary;
    }
  }

  &__meta {
    display: flex;
    flex-direction: column;
    min-width: 0;
    flex: 1;
  }

  &__name {
    font-size: 13px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &__size {
    font-size: 11.5px;
    color: $text-secondary;
  }

  &__actions {
    display: flex;
    gap: 2px;
  }
}

.panel-title {
  margin: 0 0 16px;
  font-size: 15px;
  font-weight: 600;
}

.settings {
  :deep(.el-form-item) {
    margin-bottom: 16px;
  }

  :deep(.el-radio-group) {
    flex-wrap: wrap;
  }
}

.convert-button {
  width: 100%;
  margin-top: 4px;
}

.server-alert {
  margin-top: 14px;
}

.result {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px dashed $border-color;

  &--local {
    padding-top: 8px;
  }

  &__title {
    font-size: 14px;
    font-weight: 600;
    margin-bottom: 10px;
  }

  &__list {
    margin: 0 0 16px;
    display: flex;
    flex-direction: column;
    gap: 6px;
    font-size: 12.5px;

    div {
      display: flex;
      justify-content: space-between;
      gap: 12px;
    }

    dt {
      color: $text-secondary;
      flex: 0 0 auto;
    }

    dd {
      margin: 0;
      text-align: right;
      word-break: break-all;
    }
  }

  &__path {
    font-size: 11.5px;
    word-break: break-all;
  }
}

@media (max-width: 1080px) {
  .workspace {
    grid-template-columns: 1fr;
  }
}
</style>
