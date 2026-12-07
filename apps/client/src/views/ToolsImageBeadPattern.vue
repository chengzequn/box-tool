<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

import FileDropzone from '@/components/FileDropzone.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import {
  PAPER_OPTIONS,
  PAPER_SIZES,
  printableArea,
  printImage,
  type PaperSize,
  type PrintOrientation
} from '@/composables/usePrint'
import { formatBytes } from '@/utils/format'

interface BeadColor {
  code: string
  name: string
  hex: string
}

interface BeadPattern {
  cols: number
  rows: number
  /** 色卡下标，null 表示留空（透明区域） */
  cells: Array<number | null>
  counts: Map<number, number>
}

const MAX_FILE_SIZE = 20 * 1024 * 1024
const EXPORT_CELL = 28
const MAX_ROWS = 80
const FONT_FAMILY = '"JetBrains Mono", Consolas, monospace'

/** 常用拼豆色卡：色号 + 中文名 + 参考色值。 */
const PALETTE: BeadColor[] = [
  { code: 'W1', name: '白色', hex: '#FFFFFF' },
  { code: 'W2', name: '米白', hex: '#F5F0E1' },
  { code: 'GY1', name: '浅灰', hex: '#D9DDE3' },
  { code: 'GY2', name: '灰色', hex: '#9CA3AF' },
  { code: 'GY3', name: '深灰', hex: '#4B5563' },
  { code: 'BK', name: '黑色', hex: '#1F2937' },
  { code: 'R1', name: '红色', hex: '#E60012' },
  { code: 'R2', name: '深红', hex: '#A31521' },
  { code: 'PK1', name: '粉色', hex: '#FF9EB5' },
  { code: 'PK2', name: '玫红', hex: '#E0218A' },
  { code: 'OR1', name: '橙色', hex: '#FF7F00' },
  { code: 'OR2', name: '浅橙', hex: '#FFB84D' },
  { code: 'Y1', name: '黄色', hex: '#FFD700' },
  { code: 'Y2', name: '浅黄', hex: '#FFF176' },
  { code: 'Y3', name: '米黄', hex: '#F0E2B6' },
  { code: 'GN1', name: '浅绿', hex: '#A8E6A1' },
  { code: 'GN2', name: '绿色', hex: '#3AA655' },
  { code: 'GN3', name: '深绿', hex: '#1B6B3A' },
  { code: 'GN4', name: '薄荷绿', hex: '#8FE3CF' },
  { code: 'BL1', name: '浅蓝', hex: '#9FD3FF' },
  { code: 'BL2', name: '蓝色', hex: '#2E7BDD' },
  { code: 'BL3', name: '深蓝', hex: '#1B3A8F' },
  { code: 'CY1', name: '青色', hex: '#3FC7C7' },
  { code: 'PU1', name: '紫色', hex: '#9B5DE5' },
  { code: 'PU2', name: '浅紫', hex: '#C9A7EB' },
  { code: 'PU3', name: '深紫', hex: '#6B3FA0' },
  { code: 'BR1', name: '棕色', hex: '#8B5A2B' },
  { code: 'BR2', name: '浅棕', hex: '#C49A6C' },
  { code: 'BE1', name: '肤色', hex: '#F1C27D' },
  { code: 'GD1', name: '金色', hex: '#D4AF37' },
  { code: 'SL1', name: '银色', hex: '#C0C7CF' }
]

const PALETTE_RGB = PALETTE.map((color) => ({
  code: color.code,
  rgb: [
    parseInt(color.hex.slice(1, 3), 16),
    parseInt(color.hex.slice(3, 5), 16),
    parseInt(color.hex.slice(5, 7), 16)
  ] as const
}))

const { items, replaceFiles } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif', 'webp'],
  maxFiles: 1,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF/WEBP'
})

const columns = ref(29)
const preserveTransparent = ref(true)
const showGrid = ref(true)
const showCodes = ref(true)
const printActualSize = ref(true)
const paper = ref<PaperSize>('A4')
const orientation = ref<PrintOrientation>('portrait')
const previewCell = ref(18)
const sourceImage = ref<HTMLImageElement | null>(null)
const pattern = ref<BeadPattern | null>(null)
const previewCanvas = ref<HTMLCanvasElement | null>(null)
const exporting = ref(false)

const photo = computed(() => items.value[0] ?? null)

const stats = computed(() => {
  if (!pattern.value) {
    return []
  }
  return Array.from(pattern.value.counts.entries())
    .map(([index, count]) => ({ ...PALETTE[index], count }))
    .sort((left, right) => right.count - left.count)
})

const beadCount = computed(
  () => pattern.value?.cells.reduce<number>((sum, cell) => sum + (cell === null ? 0 : 1), 0) ?? 0
)

watch(
  () => photo.value?.preview,
  (url) => {
    if (!url) {
      sourceImage.value = null
      pattern.value = null
      return
    }
    const image = new Image()
    image.onload = () => {
      sourceImage.value = image
      rebuild()
    }
    image.onerror = () => {
      sourceImage.value = null
      pattern.value = null
      ElMessage.error('照片加载失败，请换一张试试')
    }
    image.src = url
  }
)
watch([columns, preserveTransparent], () => rebuild())
watch([pattern, previewCell, showGrid, showCodes], () => renderPreview())
watch(previewCanvas, () => renderPreview())

function onSelect(files: File[]) {
  replaceFiles(files)
}

/** 把照片降采样到网格并逐格匹配最接近的色卡。 */
function rebuild() {
  const image = sourceImage.value
  if (!image || image.naturalWidth === 0) {
    pattern.value = null
    return
  }
  const cols = Math.max(4, Math.min(80, Math.round(columns.value)))
  const rows = Math.max(4, Math.min(MAX_ROWS, Math.round((cols * image.naturalHeight) / image.naturalWidth)))
  const sampler = document.createElement('canvas')
  sampler.width = cols
  sampler.height = rows
  const context = sampler.getContext('2d', { willReadFrequently: true })
  if (!context) {
    ElMessage.error('当前环境不支持 Canvas 取色')
    return
  }
  context.imageSmoothingEnabled = true
  context.imageSmoothingQuality = 'high'
  context.drawImage(image, 0, 0, cols, rows)
  const pixels = context.getImageData(0, 0, cols, rows).data

  const cells: Array<number | null> = []
  const counts = new Map<number, number>()
  for (let index = 0; index < cols * rows; index += 1) {
    const offset = index * 4
    const alpha = pixels[offset + 3]
    if (alpha < 128 && preserveTransparent.value) {
      cells.push(null)
      continue
    }
    const matched = nearestColor(pixels[offset], pixels[offset + 1], pixels[offset + 2])
    cells.push(matched)
    counts.set(matched, (counts.get(matched) ?? 0) + 1)
  }
  pattern.value = { cols, rows, cells, counts }
}

function nearestColor(red: number, green: number, blue: number): number {
  let best = 0
  let bestDistance = Number.POSITIVE_INFINITY
  PALETTE_RGB.forEach((entry, index) => {
    const dr = red - entry.rgb[0]
    const dg = green - entry.rgb[1]
    const db = blue - entry.rgb[2]
    const distance = dr * dr + dg * dg + db * db
    if (distance < bestDistance) {
      bestDistance = distance
      best = index
    }
  })
  return best
}

function contrastText(hex: string): string {
  const red = parseInt(hex.slice(1, 3), 16)
  const green = parseInt(hex.slice(3, 5), 16)
  const blue = parseInt(hex.slice(5, 7), 16)
  return (red * 299 + green * 587 + blue * 114) / 1000 > 150 ? '#111827' : '#FFFFFF'
}

/** 把网格绘制到画布，预览与导出共用。 */
function renderPattern(canvas: HTMLCanvasElement, data: BeadPattern, cell: number, grid: boolean, codes: boolean) {
  canvas.width = data.cols * cell
  canvas.height = data.rows * cell
  const context = canvas.getContext('2d')
  if (!context) {
    return
  }
  context.clearRect(0, 0, canvas.width, canvas.height)

  data.cells.forEach((colorIndex, index) => {
    if (colorIndex === null) {
      return
    }
    const color = PALETTE[colorIndex]
    const x = (index % data.cols) * cell
    const y = Math.floor(index / data.cols) * cell
    context.fillStyle = color.hex
    context.fillRect(x, y, cell, cell)
    if (codes && cell >= 20) {
      context.fillStyle = contrastText(color.hex)
      context.font = `600 ${Math.max(8, Math.round(cell * 0.3))}px ${FONT_FAMILY}`
      context.textAlign = 'center'
      context.textBaseline = 'middle'
      context.fillText(color.code, x + cell / 2, y + cell / 2)
    }
  })

  if (!grid) {
    return
  }
  const drawLines = (step: number, stroke: string, lineWidth: number) => {
    context.beginPath()
    context.strokeStyle = stroke
    context.lineWidth = lineWidth
    for (let col = 0; col <= data.cols; col += step) {
      const x = col * cell + 0.5
      context.moveTo(x, 0)
      context.lineTo(x, canvas.height)
    }
    for (let row = 0; row <= data.rows; row += step) {
      const y = row * cell + 0.5
      context.moveTo(0, y)
      context.lineTo(canvas.width, y)
    }
    context.stroke()
  }
  drawLines(1, 'rgba(15, 23, 42, 0.22)', 1)
  drawLines(5, 'rgba(15, 23, 42, 0.6)', 2)
}

function renderPreview() {
  const canvas = previewCanvas.value
  const data = pattern.value
  if (!canvas || !data) {
    return
  }
  renderPattern(canvas, data, previewCell.value, showGrid.value, showCodes.value)
}

/** 生成带色号与网格的图纸画布，下载与打印共用。 */
function buildExportCanvas(): HTMLCanvasElement | null {
  if (!pattern.value) {
    ElMessage.warning('请先上传照片')
    return null
  }
  const canvas = document.createElement('canvas')
  renderPattern(canvas, pattern.value, EXPORT_CELL, showGrid.value, showCodes.value)
  return canvas
}

/** 导出带色号与网格的图纸 PNG。 */
function exportImage() {
  const canvas = buildExportCanvas()
  if (!canvas || !pattern.value) {
    return
  }
  const link = document.createElement('a')
  link.href = canvas.toDataURL('image/png')
  link.download = `拼豆图纸-${pattern.value.cols}x${pattern.value.rows}.png`
  link.click()
  ElMessage.success('图纸已导出为 PNG')
}

/** 打印图纸；默认按 5mm/格还原实际尺寸，便于直接摆在底板上。 */
function handlePrint() {
  const canvas = buildExportCanvas()
  if (!canvas || !pattern.value) {
    return
  }
  const cols = pattern.value.cols
  const rows = pattern.value.rows
  const actual = printActualSize.value
  const widthMm = actual ? cols * 5 : undefined
  const heightMm = actual ? rows * 5 : undefined
  const area = printableArea(paper.value, orientation.value)
  const overflow = widthMm !== undefined && heightMm !== undefined && (widthMm > area.width || heightMm > area.height)
  if (overflow) {
    ElMessage.warning(
      `图纸 ${widthMm}×${heightMm}mm 超出 ${PAPER_SIZES[paper.value].label} 可打印区域，将自动缩小`
    )
  }
  const paperLabel = PAPER_SIZES[paper.value].label
  const direction = orientation.value === 'landscape' ? '横向' : '纵向'
  printImage(canvas.toDataURL('image/png'), {
    title: '拼豆图纸',
    subtitle: actual
      ? `${cols} × ${rows} 格 · ${widthMm}×${heightMm}mm · ${paperLabel} ${direction}${
          overflow ? '（已缩小）' : ' · 请选择实际大小 / 100%'
        }`
      : `${cols} × ${rows} 格 · ${paperLabel} ${direction} · 适应页面打印`,
    widthMm: overflow ? undefined : widthMm,
    paper: paper.value,
    orientation: orientation.value
  })
}

/** 导出按用量排序的配色清单，方便备豆。 */
function exportList() {
  if (!pattern.value) {
    ElMessage.warning('请先上传照片')
    return
  }
  const lines = [
    '拼豆图纸 · 配色清单',
    `网格：${pattern.value.cols} × ${pattern.value.rows}`,
    `总豆数：${beadCount.value}`,
    '',
    '色号\t颜色\t数量',
    ...stats.value.map((item) => `${item.code}\t${item.name}\t${item.count}`)
  ]
  const url = URL.createObjectURL(new Blob([lines.join('\r\n')], { type: 'text/plain;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = '拼豆配色清单.txt'
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  ElMessage.success('配色清单已导出')
}
</script>

<template>
  <ToolPanel
    title="照片制作拼豆图纸"
    description="上传照片，本地降采样为拼豆网格并匹配色号；可导出带色号的图纸 PNG 和配色清单，全程不上传照片。"
    tag-text="本地处理 · 不上传"
    tag-type="success"
    :settings-width="330"
  >
    <template #workspace>
      <FileDropzone
        title="拖拽照片到这里，或点击选择"
        hint="支持 JPG / PNG / BMP / GIF / WEBP，单张不超过 20MB"
        accept="image/jpeg,image/png,image/bmp,image/gif,image/webp"
        @select="onSelect"
      />

      <template v-if="pattern">
        <div class="pattern-head">
          <strong>拼豆图纸</strong>
          <span class="text-secondary">
            {{ pattern.cols }} × {{ pattern.rows }} 格 · 共 {{ beadCount }} 颗 · {{ stats.length }} 种颜色
          </span>
        </div>
        <div class="pattern-stage">
          <canvas ref="previewCanvas" class="pattern-canvas" />
        </div>
        <div class="pattern-actions">
          <el-button type="primary" :loading="exporting" @click="exportImage">导出图纸 PNG</el-button>
          <el-button @click="handlePrint">打印图纸</el-button>
          <el-button @click="exportList">导出配色清单</el-button>
        </div>
      </template>
      <el-empty v-else description="上传照片后这里会生成拼豆图纸" :image-size="76" />
    </template>

    <template #settings>
      <h2 class="panel-title">图纸设置</h2>
      <el-form label-position="top" class="pattern-form">
        <el-form-item label="横向格数">
          <div class="inline-field">
            <el-slider v-model="columns" :min="8" :max="80" :step="1" class="inline-field__slider" />
            <span class="inline-field__value">{{ columns }}</span>
          </div>
        </el-form-item>

        <el-form-item label="预览放大">
          <div class="inline-field">
            <el-slider v-model="previewCell" :min="8" :max="32" :step="1" class="inline-field__slider" />
            <span class="inline-field__value">{{ previewCell }}px</span>
          </div>
        </el-form-item>

        <el-form-item label="显示网格线">
          <el-switch v-model="showGrid" />
        </el-form-item>

        <el-form-item label="格内显示色号">
          <el-switch v-model="showCodes" />
        </el-form-item>

        <el-form-item label="透明区域留空">
          <el-switch v-model="preserveTransparent" />
        </el-form-item>

        <el-form-item label="按 5mm/格打印">
          <el-switch v-model="printActualSize" />
        </el-form-item>

        <el-form-item label="纸张大小">
          <el-select v-model="paper" style="width: 100%">
            <el-option
              v-for="option in PAPER_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="打印方向">
          <el-radio-group v-model="orientation">
            <el-radio-button value="portrait">纵向</el-radio-button>
            <el-radio-button value="landscape">横向</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <div class="stats-head">
        <h2 class="panel-title">配色统计</h2>
        <span class="text-secondary">按用量排序</span>
      </div>
      <div v-if="stats.length" class="stats-list">
        <div v-for="item in stats" :key="item.code" class="stats-row">
          <span class="stats-row__swatch" :style="{ background: item.hex }" />
          <span class="stats-row__code">{{ item.code }}</span>
          <span class="stats-row__name">{{ item.name }}</span>
          <span class="stats-row__count">{{ item.count }}</span>
        </div>
      </div>
      <p v-else class="form-hint">上传照片后显示所需豆子数量。</p>

      <p class="form-hint">
        色卡为常用拼豆参考色（{{ PALETTE.length }} 色），不同品牌色号可能有差异；导出图纸为
        {{ EXPORT_CELL }}px/格，每 5 格有加粗参考线。
      </p>
    </template>
  </ToolPanel>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.pattern-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px dashed $border-color;
  font-size: 13px;
}

.pattern-stage {
  max-height: 520px;
  margin-top: 12px;
  padding: 12px;
  overflow: auto;
  border: 1px solid $border-color;
  border-radius: $radius-lg;
  background: #f8f9fc;
}

.pattern-canvas {
  display: block;
  image-rendering: pixelated;
}

.pattern-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}

.pattern-form {
  margin-top: 14px;
}

.inline-field {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;

  &__slider {
    flex: 1;
    min-width: 0;
  }

  &__value {
    min-width: 46px;
    font-size: 12px;
    color: $text-secondary;
    text-align: right;
  }
}

.stats-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-top: 6px;
  padding-top: 12px;
  border-top: 1px dashed $border-color;
}

.stats-list {
  max-height: 230px;
  margin-top: 8px;
  overflow-y: auto;
}

.stats-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 0;
  border-bottom: 1px dashed $border-color;
  font-size: 12px;

  &__swatch {
    width: 16px;
    height: 16px;
    flex: 0 0 16px;
    border: 1px solid rgba(0, 0, 0, 0.12);
    border-radius: 4px;
  }

  &__code {
    min-width: 36px;
    font-family: 'JetBrains Mono', Consolas, monospace;
    color: $primary;
  }

  &__name {
    flex: 1;
    color: $text-secondary;
  }

  &__count {
    font-weight: 600;
  }
}
</style>
