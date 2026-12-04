<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { splitPdf } from '@/api/tool'
import type { PdfSplitOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'pdf-split'
const MAX_FILE_SIZE = 50 * 1024 * 1024

const { items, replaceFiles, remove, clear } = useFileQueue({
  extensions: ['pdf'],
  maxFiles: 1,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'PDF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<PdfSplitOptions>({ mode: 'EVERY_PAGE', ranges: '', fileName: '' })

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
  if (options.value.mode === 'RANGE' && !options.value.ranges?.trim()) {
    ElMessage.warning('请填写页码范围，例如 1-3,5')
    return
  }
  await run(
    () =>
      splitPdf(file, {
        mode: options.value.mode,
        ranges: options.value.mode === 'RANGE' ? options.value.ranges?.trim() : undefined,
        fileName: options.value.fileName?.trim() || undefined
      }),
    options.value.mode === 'EVERY_PAGE' ? '已按页拆分' : '已按页码范围拆分'
  )
}
</script>

<template>
  <ToolPanel
    title="PDF 拆分"
    :description="`单个 PDF 不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；按页拆分逐页生成文件，多文件会自动打包为 ZIP 下载。`"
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
      <h2 class="panel-title">拆分设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="拆分方式">
          <el-radio-group v-model="options.mode">
            <el-radio-button value="EVERY_PAGE">每页一个文件</el-radio-button>
            <el-radio-button value="RANGE">按页码范围</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="options.mode === 'RANGE'" label="页码范围">
          <el-input v-model="options.ranges" placeholder="例如 1-3,5" clearable />
          <span class="form-hint">用逗号分隔多段，逗号内用短横线表示区间</span>
        </el-form-item>
        <el-form-item label="输出文件名">
          <el-input v-model="options.fileName" placeholder="留空按原文件名生成" clearable />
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
        {{ running ? '拆分中…' : '开始拆分' }}
      </el-button>

      <ResultPanel :result="result" :downloading="downloading" download-text="下载结果" @download="download" />
    </template>
  </ToolPanel>
</template>
