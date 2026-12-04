<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { watermarkImages } from '@/api/tool'
import type { ImageWatermarkOptions, WatermarkPosition } from '@/api/types'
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

const { items, addFiles, move, remove, clear } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif'],
  maxFiles: MAX_FILES,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<ImageWatermarkOptions>({
  text: '仅供内部使用',
  fontSize: 32,
  color: '#FFFFFF',
  opacity: 55,
  position: 'BOTTOM_RIGHT',
  padding: 24,
  format: 'AUTO',
  fileName: ''
})

function onSelect(files: File[]) {
  addFiles(files)
  reset()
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
        color: options.value.color || '#FFFFFF',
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
    )}；文字水印会带一层浅描边阴影，保证深浅背景都清晰。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone :disabled="running" @select="onSelect" />
      <FileQueue :items="items" unit="张" empty-text="还没有选择图片" @remove="remove" @move="move" @clear="clear" />
    </template>

    <template #settings>
      <h2 class="panel-title">水印设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="水印文字">
          <el-input v-model="options.text" maxlength="50" show-word-limit clearable />
        </el-form-item>
        <el-form-item label="位置">
          <el-select v-model="options.position">
            <el-option v-for="item in POSITIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="字号（像素）">
          <el-slider v-model="options.fontSize" :min="8" :max="200" :step="1" show-input />
        </el-form-item>
        <el-form-item label="颜色">
          <el-color-picker v-model="options.color" :predefine="['#FFFFFF', '#000000', '#FF4D4F', '#3D6BFF']" />
        </el-form-item>
        <el-form-item label="不透明度（%）">
          <el-slider v-model="options.opacity" :min="5" :max="100" :step="1" show-input />
        </el-form-item>
        <el-form-item label="边距（像素）">
          <el-slider v-model="options.padding" :min="0" :max="200" :step="1" show-input />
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
