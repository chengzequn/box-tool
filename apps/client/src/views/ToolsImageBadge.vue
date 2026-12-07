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
  type PaperSize
} from '@/composables/usePrint'
import { formatBytes } from '@/utils/format'

type BadgeShape = 'circle' | 'rounded' | 'hexagon'

interface BadgeOptions {
  shape: BadgeShape
  borderWidth: number
  borderColor: string
  backgroundColor: string
  zoom: number
  offsetX: number
  offsetY: number
  title: string
  titleColor: string
  fontSize: number
}

const MAX_FILE_SIZE = 20 * 1024 * 1024
const OUTPUT_SIZE = 1024
const PREVIEW_SIZE = 480
const RADIUS_RATIO = 0.46
const FONT_FAMILY = '"PingFang SC", "Microsoft YaHei", sans-serif'

const SHAPES: Array<{ value: BadgeShape; label: string }> = [
  { value: 'circle', label: '圆形' },
  { value: 'rounded', label: '圆角方形' },
  { value: 'hexagon', label: '六边形' }
]

const PRESETS: Array<{ label: string; options: Partial<BadgeOptions> }> = [
  {
    label: '经典圆章',
    options: {
      shape: 'circle',
      borderWidth: 32,
      borderColor: '#FFFFFF',
      backgroundColor: '#3D6BFF',
      zoom: 1,
      offsetX: 0,
      offsetY: 0,
      title: '',
      titleColor: '#FFFFFF',
      fontSize: 8
    }
  },
  {
    label: '方形工牌',
    options: {
      shape: 'rounded',
      borderWidth: 20,
      borderColor: '#1F2937',
      backgroundColor: '#F3F4F6',
      zoom: 1.1,
      offsetX: 0,
      offsetY: -6,
      title: '',
      titleColor: '#FFFFFF',
      fontSize: 7
    }
  },
  {
    label: '六边形',
    options: {
      shape: 'hexagon',
      borderWidth: 26,
      borderColor: '#F59E0B',
      backgroundColor: '#111827',
      zoom: 1,
      offsetX: 0,
      offsetY: 0,
      title: '',
      titleColor: '#FFFFFF',
      fontSize: 8
    }
  }
]

const { items, replaceFiles, clear } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif', 'webp'],
  maxFiles: 1,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF/WEBP'
})

const options = ref<BadgeOptions>({ ...(PRESETS[0].options as BadgeOptions) })
const previewCanvas = ref<HTMLCanvasElement | null>(null)
const sourceImage = ref<HTMLImageElement | null>(null)
const exporting = ref(false)
const paper = ref<PaperSize>('A4')
const badgeSizeMm = ref(100)

const photo = computed(() => items.value[0] ?? null)
const zoomLabel = computed(() => `${Math.round(options.value.zoom * 100)}%`)

watch(
  () => photo.value?.preview,
  (url) => {
    if (!url) {
      sourceImage.value = null
      drawPreview()
      return
    }
    const image = new Image()
    image.onload = () => {
      sourceImage.value = image
      drawPreview()
    }
    image.onerror = () => {
      sourceImage.value = null
      drawPreview()
      ElMessage.error('照片加载失败，请换一张试试')
    }
    image.src = url
  }
)
watch(options, () => drawPreview(), { deep: true })
watch(previewCanvas, () => drawPreview())

function onSelect(files: File[]) {
  replaceFiles(files)
}

function applyPreset(preset: (typeof PRESETS)[number]) {
  options.value = { ...options.value, ...preset.options }
}

/** 按形状画出闭合路径，供填充、裁剪与描边复用。 */
function traceShape(context: CanvasRenderingContext2D, shape: BadgeShape, size: number) {
  const center = size / 2
  const radius = size * RADIUS_RATIO
  context.beginPath()
  if (shape === 'circle') {
    context.arc(center, center, radius, 0, Math.PI * 2)
  } else if (shape === 'rounded') {
    const corner = radius * 0.28
    const left = center - radius
    const top = center - radius
    const diameter = radius * 2
    context.moveTo(left + corner, top)
    context.arcTo(left + diameter, top, left + diameter, top + diameter, corner)
    context.arcTo(left + diameter, top + diameter, left, top + diameter, corner)
    context.arcTo(left, top + diameter, left, top, corner)
    context.arcTo(left, top, left + diameter, top, corner)
  } else {
    for (let index = 0; index < 6; index += 1) {
      const angle = -Math.PI / 2 + (index * Math.PI) / 3
      const x = center + radius * Math.cos(angle)
      const y = center + radius * Math.sin(angle)
      if (index === 0) {
        context.moveTo(x, y)
      } else {
        context.lineTo(x, y)
      }
    }
  }
  context.closePath()
}

/** 在指定尺寸的画布上合成徽章；预览与导出共用同一套算法。 */
function drawBadge(
  context: CanvasRenderingContext2D,
  image: HTMLImageElement | null,
  config: BadgeOptions,
  size: number
) {
  const center = size / 2
  const radius = size * RADIUS_RATIO
  context.clearRect(0, 0, size, size)

  traceShape(context, config.shape, size)
  context.fillStyle = config.backgroundColor || '#3D6BFF'
  context.fill()

  if (image && image.naturalWidth > 0 && image.naturalHeight > 0) {
    context.save()
    traceShape(context, config.shape, size)
    context.clip()
    const target = radius * 2
    const scale = Math.max(target / image.naturalWidth, target / image.naturalHeight) * config.zoom
    const width = image.naturalWidth * scale
    const height = image.naturalHeight * scale
    const x = center - width / 2 + (config.offsetX / 100) * target
    const y = center - height / 2 + (config.offsetY / 100) * target
    context.drawImage(image, x, y, width, height)
    context.restore()
  }

  if (config.borderWidth > 0) {
    traceShape(context, config.shape, size)
    context.lineWidth = config.borderWidth * (size / OUTPUT_SIZE)
    context.strokeStyle = config.borderColor || '#FFFFFF'
    context.stroke()
  }

  const title = config.title.trim()
  if (title) {
    const fontSize = size * (config.fontSize / 100)
    context.save()
    context.font = `bold ${fontSize}px ${FONT_FAMILY}`
    context.textAlign = 'center'
    context.textBaseline = 'middle'
    context.lineJoin = 'round'
    context.lineWidth = Math.max(2, fontSize * 0.16)
    context.strokeStyle = 'rgba(0, 0, 0, 0.55)'
    context.fillStyle = config.titleColor || '#FFFFFF'
    const y = center + radius * 0.68
    const maxWidth = radius * 1.75
    context.strokeText(title, center, y, maxWidth)
    context.fillText(title, center, y, maxWidth)
    context.restore()
  }
}

function drawPreview() {
  const canvas = previewCanvas.value
  if (!canvas) {
    return
  }
  canvas.width = PREVIEW_SIZE
  canvas.height = PREVIEW_SIZE
  const context = canvas.getContext('2d')
  if (!context) {
    return
  }
  drawBadge(context, sourceImage.value, options.value, PREVIEW_SIZE)
}

/** 生成原始分辨率的徽章画布，下载与打印共用。 */
function buildExportCanvas(): HTMLCanvasElement | null {
  if (!photo.value) {
    ElMessage.warning('请先上传一张照片')
    return null
  }
  const canvas = document.createElement('canvas')
  canvas.width = OUTPUT_SIZE
  canvas.height = OUTPUT_SIZE
  const context = canvas.getContext('2d')
  if (!context) {
    ElMessage.error('当前环境不支持 Canvas 导出')
    return null
  }
  drawBadge(context, sourceImage.value, options.value, OUTPUT_SIZE)
  return canvas
}

/** 用原始分辨率导出透明 PNG，全程不上传。 */
async function handleDownload() {
  const canvas = buildExportCanvas()
  if (!canvas) {
    return
  }
  exporting.value = true
  try {
    const link = document.createElement('a')
    link.href = canvas.toDataURL('image/png')
    link.download = `徽章-${Date.now()}.png`
    link.click()
    ElMessage.success('徽章已导出为 PNG（1024×1024，透明背景）')
  } catch {
    ElMessage.error('导出失败，请重试')
  } finally {
    exporting.value = false
  }
}

/** 按设定尺寸打印徽章，超出纸张可打印区域时自动缩小。 */
function handlePrint() {
  const canvas = buildExportCanvas()
  if (!canvas) {
    return
  }
  const size = Math.max(10, Math.min(300, Math.round(badgeSizeMm.value)))
  const area = printableArea(paper.value, 'portrait')
  const overflow = size > area.width || size > area.height
  if (overflow) {
    ElMessage.warning(`${size}mm 徽章超出 ${PAPER_SIZES[paper.value].label} 可打印区域，将自动缩小`)
  }
  printImage(canvas.toDataURL('image/png'), {
    title: '照片徽章',
    subtitle: `${size} × ${size} mm · ${PAPER_SIZES[paper.value].label}${
      overflow ? '（已缩小）' : ' · 请选择实际大小 / 100%'
    }`,
    widthMm: overflow ? undefined : size,
    paper: paper.value
  })
}
</script>

<template>
  <ToolPanel
    title="照片制作徽章"
    description="上传一张照片，在浏览器本地合成圆形 / 圆角方形 / 六边形徽章，可调整边框、缩放、位置与文字，导出透明 PNG。"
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

      <div v-if="photo" class="badge-preview">
        <div class="badge-preview__head">
          <span>效果预览</span>
          <span class="text-secondary">{{ photo.name }} · {{ formatBytes(photo.size) }}</span>
        </div>
        <div class="badge-preview__stage">
          <canvas ref="previewCanvas" class="badge-preview__canvas" />
        </div>
        <div class="badge-preview__actions">
          <el-button type="primary" :loading="exporting" @click="handleDownload">下载徽章 PNG</el-button>
          <el-button @click="handlePrint">打印徽章</el-button>
          <el-button @click="clear">重新选择照片</el-button>
        </div>
      </div>
      <el-empty v-else description="上传照片后这里会实时预览徽章" :image-size="76" />
    </template>

    <template #settings>
      <h2 class="panel-title">徽章设置</h2>
      <el-form label-position="top" class="badge-form">
        <el-form-item label="快速样式">
          <div class="preset-row">
            <el-button
              v-for="preset in PRESETS"
              :key="preset.label"
              size="small"
              :type="options.shape === preset.options.shape ? 'primary' : 'default'"
              plain
              @click="applyPreset(preset)"
            >
              {{ preset.label }}
            </el-button>
          </div>
        </el-form-item>

        <el-form-item label="形状">
          <el-radio-group v-model="options.shape">
            <el-radio-button v-for="shape in SHAPES" :key="shape.value" :value="shape.value">
              {{ shape.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="边框">
          <div class="inline-field">
            <el-slider v-model="options.borderWidth" :min="0" :max="80" :step="2" class="inline-field__slider" />
            <span class="inline-field__value">{{ options.borderWidth }}</span>
            <el-color-picker v-model="options.borderColor" size="small" />
          </div>
        </el-form-item>

        <el-form-item label="底色">
          <el-color-picker v-model="options.backgroundColor" />
        </el-form-item>

        <el-form-item label="照片缩放">
          <div class="inline-field">
            <el-slider v-model="options.zoom" :min="1" :max="3" :step="0.05" class="inline-field__slider" />
            <span class="inline-field__value">{{ zoomLabel }}</span>
          </div>
        </el-form-item>

        <el-form-item label="水平位置">
          <div class="inline-field">
            <el-slider v-model="options.offsetX" :min="-30" :max="30" :step="1" class="inline-field__slider" />
            <span class="inline-field__value">{{ options.offsetX }}</span>
          </div>
        </el-form-item>

        <el-form-item label="垂直位置">
          <div class="inline-field">
            <el-slider v-model="options.offsetY" :min="-30" :max="30" :step="1" class="inline-field__slider" />
            <span class="inline-field__value">{{ options.offsetY }}</span>
          </div>
        </el-form-item>

        <el-form-item label="徽章文字">
          <el-input v-model="options.title" maxlength="16" placeholder="可选，例如姓名或部门" />
        </el-form-item>

        <el-form-item label="文字颜色与大小">
          <div class="inline-field">
            <el-color-picker v-model="options.titleColor" size="small" />
            <el-slider v-model="options.fontSize" :min="4" :max="14" :step="0.5" class="inline-field__slider" />
            <span class="inline-field__value">{{ options.fontSize }}</span>
          </div>
        </el-form-item>

        <el-form-item label="徽章打印尺寸">
          <div class="inline-field">
            <el-slider v-model="badgeSizeMm" :min="10" :max="300" :step="5" class="inline-field__slider" />
            <span class="inline-field__value">{{ badgeSizeMm }}mm</span>
          </div>
        </el-form-item>

        <el-form-item label="打印纸张">
          <el-select v-model="paper" style="width: 100%">
            <el-option
              v-for="option in PAPER_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
      </el-form>

      <p class="form-hint">照片只在当前设备处理，不会上传；导出为 1024×1024 透明 PNG。</p>
    </template>
  </ToolPanel>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.badge-preview {
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px dashed $border-color;

  &__head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 12px;
    font-size: 13px;
    font-weight: 500;
  }

  &__stage {
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 16px;
    border: 1px solid $border-color;
    border-radius: $radius-lg;
    background-color: #fff;
    background-image:
      linear-gradient(45deg, #f1f3f8 25%, transparent 25%),
      linear-gradient(-45deg, #f1f3f8 25%, transparent 25%),
      linear-gradient(45deg, transparent 75%, #f1f3f8 75%),
      linear-gradient(-45deg, transparent 75%, #f1f3f8 75%);
    background-position: 0 0, 0 10px, 10px -10px, -10px 0;
    background-size: 20px 20px;
  }

  &__canvas {
    display: block;
    max-width: 100%;
    height: auto;
    aspect-ratio: 1;
  }

  &__actions {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;
    margin-top: 14px;
  }
}

.badge-form {
  margin-top: 14px;
}

.preset-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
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
    min-width: 42px;
    font-size: 12px;
    color: $text-secondary;
    text-align: right;
  }
}
</style>
