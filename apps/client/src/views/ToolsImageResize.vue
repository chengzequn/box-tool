<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { resizeImages } from '@/api/tool'
import type { ImageResizeOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'image-resize'
const MAX_FILES = 20
const MAX_FILE_SIZE = 20 * 1024 * 1024

const { items, addFiles, move, remove, clear } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif'],
  maxFiles: MAX_FILES,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<ImageResizeOptions>({
  width: 1280,
  height: 0,
  keepRatio: true,
  allowUpscale: false,
  format: 'AUTO',
  fileName: ''
})

function onSelect(files: File[]) {
  addFiles(files)
  reset()
}

async function handleRun() {
  if (items.value.length === 0) {
    ElMessage.warning('请先选择要调整的图片')
    return
  }
  if (options.value.width <= 0 && options.value.height <= 0) {
    ElMessage.warning('请至少填写目标宽度或高度')
    return
  }
  const files = items.value.map((item) => item.file)
  await run(
    () => resizeImages(files, { ...options.value, fileName: options.value.fileName?.trim() || undefined }),
    `已处理 ${files.length} 张图片`
  )
}
</script>

<template>
  <ToolPanel
    title="图片尺寸调整"
    :description="`最多 ${MAX_FILES} 张、单张不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；宽度或高度填 0 表示按比例自动推导，等比缩放时按目标框取较小边。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone :disabled="running" @select="onSelect" />
      <FileQueue :items="items" unit="张" empty-text="还没有选择图片" @remove="remove" @move="move" @clear="clear" />
    </template>

    <template #settings>
      <h2 class="panel-title">尺寸设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="目标宽度（像素）">
          <el-input-number v-model="options.width" :min="0" :max="12000" :step="10" controls-position="right" />
        </el-form-item>
        <el-form-item label="目标高度（像素）">
          <el-input-number v-model="options.height" :min="0" :max="12000" :step="10" controls-position="right" />
        </el-form-item>
        <el-form-item label="保持宽高比">
          <el-switch v-model="options.keepRatio" />
        </el-form-item>
        <el-form-item label="允许放大">
          <el-switch v-model="options.allowUpscale" />
          <span class="form-hint">关闭时目标尺寸超过原图将保持原样</span>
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
        {{ running ? '处理中…' : '开始调整' }}
      </el-button>

      <ResultPanel :result="result" :downloading="downloading" @download="download" />
    </template>
  </ToolPanel>
</template>
