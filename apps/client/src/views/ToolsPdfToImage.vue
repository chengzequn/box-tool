<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { pdfToImages } from '@/api/tool'
import type { PdfToImageOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'pdf-to-image'
const MAX_FILE_SIZE = 50 * 1024 * 1024

const { items, replaceFiles, remove, clear } = useFileQueue({
  extensions: ['pdf'],
  maxFiles: 1,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'PDF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<PdfToImageOptions>({ dpi: 150, format: 'PNG', fileName: '' })

function onSelect(files: File[]) {
  replaceFiles(files)
  reset()
}

async function handleRun() {
  const file = items.value[0]?.file
  if (!file) {
    ElMessage.warning('请先选择 1 个 PDF 文件')
    return
  }
  await run(
    () => pdfToImages(file, { ...options.value, fileName: options.value.fileName?.trim() || undefined }),
    'PDF 已渲染为图片'
  )
}
</script>

<template>
  <ToolPanel
    title="PDF 转图片"
    :description="`单个 PDF 不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；逐页渲染，单页直接输出图片，多页自动打包为 ZIP。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone
        :disabled="running"
        title="拖拽 PDF 到这里，或点击选择文件"
        hint="支持单个 PDF 文件"
        accept="application/pdf,.pdf"
        @select="onSelect"
      />
      <FileQueue
        :items="items"
        :sortable="false"
        unit="个"
        empty-text="还没有选择 PDF"
        @remove="remove"
        @clear="clear"
      />
    </template>

    <template #settings>
      <h2 class="panel-title">渲染设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="输出格式">
          <el-radio-group v-model="options.format">
            <el-radio-button value="PNG">PNG</el-radio-button>
            <el-radio-button value="JPEG">JPEG</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="清晰度（DPI）">
          <el-slider v-model="options.dpi" :min="72" :max="300" :step="1" show-input />
          <span class="form-hint">DPI 越高越清晰，文件体积与渲染耗时也越大</span>
        </el-form-item>
        <el-form-item label="输出文件名">
          <el-input v-model="options.fileName" placeholder="留空按页码命名" clearable />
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
        {{ running ? '渲染中…' : '开始转换' }}
      </el-button>

      <ResultPanel :result="result" :downloading="downloading" @download="download" />
    </template>
  </ToolPanel>
</template>
