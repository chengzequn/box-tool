<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

import { mergePdfs } from '@/api/tool'
import type { PdfMergeOptions } from '@/api/types'
import FileDropzone from '@/components/FileDropzone.vue'
import FileQueue from '@/components/tool/FileQueue.vue'
import ResultPanel from '@/components/tool/ResultPanel.vue'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useFileQueue } from '@/composables/useFileQueue'
import { useToolRunner } from '@/composables/useToolRunner'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'pdf-merge'
const MAX_FILES = 20
const MAX_FILE_SIZE = 50 * 1024 * 1024

const { items, addFiles, move, remove, clear } = useFileQueue({
  extensions: ['pdf'],
  maxFiles: MAX_FILES,
  maxFileSize: MAX_FILE_SIZE,
  typeLabel: 'PDF'
})
const { running, downloading, result, run, reset, download } = useToolRunner(TOOL_CODE)

const options = ref<PdfMergeOptions>({ fileName: '' })

function onSelect(files: File[]) {
  addFiles(files)
  reset()
}

async function handleRun() {
  if (items.value.length < 2) {
    ElMessage.warning('请至少选择 2 个 PDF 文件')
    return
  }
  const files = items.value.map((item) => item.file)
  await run(
    () => mergePdfs(files, { fileName: options.value.fileName?.trim() || undefined }),
    `已合并 ${files.length} 个 PDF`
  )
}
</script>

<template>
  <ToolPanel
    title="PDF 合并"
    :description="`最多 ${MAX_FILES} 个、单个不超过 ${formatBytes(
      MAX_FILE_SIZE
    )}；列表顺序即合并顺序，可用上下箭头调整。`"
    tag-text="服务端处理"
  >
    <template #workspace>
      <FileDropzone
        :disabled="running"
        title="拖拽 PDF 到这里，或点击选择文件"
        hint="支持 PDF 文件，可一次选择多个"
        accept="application/pdf,.pdf"
        @select="onSelect"
      />
      <FileQueue :items="items" unit="个" empty-text="还没有选择 PDF" @remove="remove" @move="move" @clear="clear" />
    </template>

    <template #settings>
      <h2 class="panel-title">输出设置</h2>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="输出文件名">
          <el-input v-model="options.fileName" placeholder="留空生成 merged.pdf" clearable />
        </el-form-item>
      </el-form>

      <el-button
        class="panel-actions"
        type="primary"
        size="large"
        :loading="running"
        :disabled="items.length < 2"
        @click="handleRun"
      >
        {{ running ? '合并中…' : '开始合并' }}
      </el-button>
      <p class="form-hint">至少需要 2 个 PDF 文件；加密 PDF 需要先解除密码。</p>

      <ResultPanel :result="result" :downloading="downloading" download-text="下载 PDF" @download="download" />
    </template>
  </ToolPanel>
</template>
