<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

import { watermarkImages } from '@/api/tool'
import type { ImageWatermarkOptions, WatermarkMode, WatermarkPosition } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'image-watermark'
const MAX_FILES = 20
const MAX_FILE_SIZE = 20 * 1024 * 1024
const PREVIEW_MAX_WIDTH = 880
const PREVIEW_MAX_HEIGHT = 480

const POSITIONS: Array<{ value: WatermarkPosition; label: string }> = [
  { value: 'TOP_LEFT', label: '左上' },
  { value: 'TOP_CENTER', label: '上中' },
  { value: 'TOP_RIGHT', label: '右上' },
  { value: 'CENTER_LEFT', label: '左中' },
  { value: 'CENTER', label: '居中' },
  { value: 'CENTER_RIGHT', label: '右中' },
  { value: 'BOTTOM_LEFT', label: '左下' },
  { value: 'BOTTOM_CENTER', label: '下中' },
  { value: 'BOTTOM_RIGHT', label: '右下' }
]

const TEMPLATES = [
  { label: '仅用于办理业务', value: '本图片仅用于【】办理使用，他用无效' },
  { label: '仅用于身份核验', value: '仅用于身份核验，再次复印无效' },
  { label: '仅供指定用途', value: '本证件仅供【】使用' }
]

const { items, addFiles, move, remove, clear } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif'],
  maxFiles: MAX_FILES,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<ImageWatermarkOptions>({
  text: '仅用于身份核验，再次复印无效',
  mode: 'TILE',
  fontSizePercent: 5,
  spacing: 2,
  angle: 30,
  color: '#9CA3AF',
  opacity: 35,
  position: 'CENTER',
  padding: 24,
  format: 'AUTO',
  fileName: ''
})
const selectedTemplate = ref('')
const previewCanvas = ref<HTMLCanvasElement | null>(null)
const previewImage = ref<HTMLImageElement | null>(null)

onMounted(() => {
  loadPreview()
})

watch(
  () => items.value[0]?.preview,
  () => loadPreview()
)
watch(options, () => drawPreview(), { deep: true })
watch(previewCanvas, () => drawPreview())

function onSelect(files: File[]) {
  addFiles(files)
  reset()
}

function applyTemplate(value: string) {
  if (!value) {
    return
  }
  options.value.text = value
  selectedTemplate.value = ''
}

/** 加载队列中第一张图片用于本地预览。 */
function loadPreview() {
  const url = items.value[0]?.preview
  if (!url) {
    previewImage.value = null
    return
  }
  const image = new Image()
  image.onload = () => {
    previewImage.value = image
    drawPreview()
  }
  image.onerror = () => {
    previewImage.value = null
  }
  image.src = url
}

/** 按当前参数在前端绘制预览，算法与服务端保持一致。 */
function drawPreview() {
  const canvas = previewCanvas.value
  const image = previewImage.value
  if (!canvas || !image) {
    return
  }
  const scale = Math.min(
    1,
    PREVIEW_MAX_WIDTH / image.naturalWidth,
    PREVIEW_MAX_HEIGHT / image.naturalHeight
  )
  const width = Math.max(1, Math.round(image.naturalWidth * scale))
  const height = Math.max(1, Math.round(image.naturalHeight * scale))
  canvas.width = width
  canvas.height = height
  const context = canvas.getContext('2d')
  if (!context) {
    return
  }
  context.clearRect(0, 0, width, height)
  context.drawImage(image, 0, 0, width, height)
  drawWatermark(context, width, height, options.value)
}

/** 与 ImageProcessor#watermark 相同的平铺 / 单条逻辑。 */
function drawWatermark(
  context: CanvasRenderingContext2D,
  width: number,
  height: number,
  config: ImageWatermarkOptions
) {
  const text = config.text.trim()
  if (!text) {
    return
  }
  const fontSize = Math.max(10, width * (config.fontSizePercent / 100))
  context.save()
  context.globalAlpha = Math.min(1, Math.max(0.01, config.opacity / 100))
  context.fillStyle = config.color || '#9CA3AF'
  context.font = `bold ${fontSize}px "PingFang SC", "Microsoft YaHei", sans-serif`
  context.textAlign = 'center'
  context.textBaseline = 'middle'

  if (config.mode === 'TILE') {
    const radians = (config.angle * Math.PI) / 180
    const cos = Math.abs(Math.cos(radians))
    const sin = Math.abs(Math.sin(radians))
    const textWidth = context.measureText(text).width
    const xStep = Math.max(1, textWidth + fontSize * config.spacing)
    const yStep = Math.max(1, fontSize + fontSize * config.spacing * 0.6)
    const halfWidth = (width * cos + height * sin) / 2 + textWidth
    const halfHeight = (width * sin + height * cos) / 2 + fontSize
    context.translate(width / 2, height / 2)
    context.rotate(-radians)
    for (let y = -halfHeight; y <= halfHeight; y += yStep) {
      for (let x = -halfWidth; x <= halfWidth; x += xStep) {
        context.fillText(text, x, y)
      }
    }
  } else {
    const textWidth = context.measureText(text).width
    const textHeight = fontSize * 1.2
    const padding = Math.max(0, config.padding)
    const x = resolveX(config.position, width, textWidth, padding)
    const y = resolveY(config.position, height, textHeight, padding)
    context.fillText(text, x + textWidth / 2, y + textHeight / 2)
  }
  context.restore()
}

function resolveX(position: WatermarkPosition, width: number, textWidth: number, padding: number) {
  if (position.endsWith('_LEFT')) {
    return padding
  }
  if (position.endsWith('_RIGHT')) {
    return Math.max(padding, width - textWidth - padding)
  }
  return Math.max(padding, (width - textWidth) / 2)
}

function resolveY(position: WatermarkPosition, height: number, textHeight: number, padding: number) {
  if (position.startsWith('TOP_')) {
    return padding
  }
  if (position.startsWith('BOTTOM_')) {
    return Math.max(padding, height - textHeight - padding)
  }
  return Math.max(padding, (height - textHeight) / 2)
}

async function handleRun() {
  if (items.value.length === 0) {
    ElMessage.warning('请先选择要加水印的图片')
    return
  }
  if (!options.value.text.trim()) {
    ElMessage.warning('请填写水印文字')
    return
  }
  const files = items.value.map((item) => item.file)
  await run(
    () =>
      watermarkImages(files, {
        ...options.value,
        text: options.value.text.trim(),
        color: options.value.color || '#9CA3AF',
        fileName: options.value.fileName?.trim() || undefined
      }),
    `已为 ${files.length} 张图片添加水印`
  )
}
</script>

<template>
  <ToolPanel
    title="图片加水印"
    :description="`最多 ${MAX_FILES} 张、单张不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；默认按字号、间距与角度平铺铺满整张图片，也可切换为居中单条。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone :disabled="running" @select="onSelect" />

      <div v-if="items.length" class="wm-preview">
        <div class="wm-preview__head">
          <span>效果预览（第 1 张）</span>
          <span class="text-secondary">{{ items[0].name }}</span>
        </div>
        <div class="wm-preview__box">
          <canvas ref="previewCanvas" />
        </div>
        <p class="form-hint">预览按屏幕尺寸缩放绘制，导出时按原图分辨率重新计算，比例一致。</p>
      </div>

      <FileQueue :items="items" unit="张" empty-text="还没有选择图片" @remove="remove" @move="move" @clear="clear" />
    </template>

    <template #settings>
      <h2 class="panel-title">水印设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="常用模板">
          <el-select :model-value="selectedTemplate" placeholder="选择后填入水印文字" clearable @change="applyTemplate">
            <el-option v-for="item in TEMPLATES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="水印文字">
          <el-input v-model="options.text" maxlength="60" show-word-limit clearable />
        </el-form-item>
        <el-form-item label="排版方式">
          <el-radio-group v-model="options.mode">
            <el-radio-button value="TILE">平铺铺满</el-radio-button>
            <el-radio-button value="SINGLE">居中单条</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="字号（占图片宽度 %）">
          <el-slider v-model="options.fontSizePercent" :min="1" :max="20" :step="0.5" show-input />
        </el-form-item>
        <template v-if="options.mode === 'TILE'">
          <el-form-item label="文字间距（字号倍数）">
            <el-slider v-model="options.spacing" :min="0.5" :max="8" :step="0.5" show-input />
          </el-form-item>
          <el-form-item label="倾斜角度（度）">
            <el-slider v-model="options.angle" :min="0" :max="90" :step="1" show-input />
          </el-form-item>
        </template>
        <template v-else>
          <el-form-item label="位置">
            <el-select v-model="options.position">
              <el-option v-for="item in POSITIONS" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="边距（像素）">
            <el-slider v-model="options.padding" :min="0" :max="200" :step="1" show-input />
          </el-form-item>
        </template>
        <el-form-item label="颜色">
          <el-color-picker
            v-model="options.color"
            :predefine="['#9CA3AF', '#FFFFFF', '#EF4444', '#1F2937', '#3D6BFF']"
          />
        </el-form-item>
        <el-form-item label="不透明度（%）">
          <el-slider v-model="options.opacity" :min="5" :max="100" :step="1" show-input />
        </el-form-item>
        <el-form-item label="输出格式">
          <el-radio-group v-model="options.format">
            <el-radio-button value="AUTO">跟随原图</el-radio-button>
            <el-radio-button value="JPEG">JPEG</el-radio-button>
            <el-radio-button value="PNG">PNG</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="输出文件名">
          <el-input v-model="options.fileName" placeholder="留空自动生成" clearable />
        </el-form-item>
      </el-form>

      <el-button
        class="panel-actions"
        type="primary"
        size="large"
        :loading="running"
        :disabled="items.length === 0"
        @click="handleRun"
      >
        {{ running ? '处理中…' : '开始加水印' }}
      </el-button>

      <ResultPanel :result="result" :downloading="downloading" @download="download" />
    </template>
  </ToolPanel>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.wm-preview {
  margin-top: 18px;

  &__head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 8px;
    font-size: 12.5px;
  }

  &__box {
    display: flex;
    align-items: flex-start;
    justify-content: center;
    max-height: 520px;
    padding: 8px;
    overflow: auto;
    border: 1px solid $border-color;
    border-radius: $radius-md;
    background: repeating-conic-gradient(#f1f5f9 0% 25%, transparent 0% 50%) 50% / 16px 16px;

    canvas {
      display: block;
      flex: none;
      max-width: 100%;
      height: auto;
      box-shadow: 0 4px 16px rgba(31, 38, 51, 0.12);
    }
  }
}
</style>
