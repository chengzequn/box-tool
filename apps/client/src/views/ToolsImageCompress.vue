<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { compressImages } from '@/api/tool'
import type { ImageCompressOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'image-compress'
const MAX_FILES = 20
const MAX_FILE_SIZE = 20 * 1024 * 1024

const { items, addFiles, move, remove, clear } = useFileQueue({
  extensions: ['jpg', 'jpeg', 'png', 'bmp', 'gif'],
  maxFiles: MAX_FILES,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'JPG/PNG/BMP/GIF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<ImageCompressOptions>({
  quality: 75,
  format: 'AUTO',
  fileName: ''
})

function onSelect(files: File[]) {
  addFiles(files)
  reset()
}

async function handleRun() {
  if (items.value.length === 0) {
    ElMessage.warning('请先选择要压缩的图片')
    return
  }
  const files = items.value.map((item) => item.file)
  await run(
    () => compressImages(files, { ...options.value, fileName: options.value.fileName?.trim() || undefined }),
    `已压缩 ${files.length} 张图片`
  )
}
</script>

<template>
  <ToolPanel
    title="图片压缩"
    :description="`最多 ${MAX_FILES} 张、单张不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；质量参数仅对 JPEG 生效，PNG 走重新编码。GIF 动图按首帧处理。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone :disabled="running" @select="onSelect" />
      <FileQueue :items="items" unit="张" empty-text="还没有选择图片" @remove="remove" @move="move" @clear="clear" />
    </template>

    <template #settings>
      <h2 class="panel-title">压缩设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="压缩质量">
          <el-slider v-model="options.quality" :min="10" :max="100" :step="1" show-input />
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
        {{ running ? '压缩中…' : '开始压缩' }}
      </el-button>

      <ResultPanel :result="result" :downloading="downloading" @download="download" />
    </template>
  </ToolPanel>
</template>
