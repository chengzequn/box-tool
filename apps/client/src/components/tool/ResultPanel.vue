<script setup lang="ts">
import { Download } from '@element-plus/icons-vue'

import type { ToolResult } from '@/api/types'
import { formatBytes, formatDateTime } from '@/utils/format'

withDefaults(
  defineProps<{
    result: ToolResult | null
    downloading?: boolean
    title?: string
    /** 下载按钮文案 */
    downloadText?: string
  }>(),
  {
    downloading: false,
    title: '处理完成',
    downloadText: '下载结果'
  }
)

const emit = defineEmits<{ (event: 'download', result: ToolResult): void }>()
</script>

<template>
  <div v-if="result" class="result">
    <div class="result__title">{{ title }}</div>
    <dl class="result__list">
      <div>
        <dt>文件名</dt>
        <dd>{{ result.fileName }}</dd>
      </div>
      <div>
        <dt>体积</dt>
        <dd>{{ formatBytes(result.size) }}</dd>
      </div>
      <div v-for="detail in result.details" :key="detail.label">
        <dt>{{ detail.label }}</dt>
        <dd>{{ detail.value }}</dd>
      </div>
      <div>
        <dt>过期时间</dt>
        <dd>{{ formatDateTime(result.expiresAt) }}</dd>
      </div>
      <div>
        <dt>剩余次数</dt>
        <dd>{{ result.remainQuota }}</dd>
      </div>
    </dl>
    <el-button type="primary" :icon="Download" :loading="downloading" @click="emit('download', result)">
      {{ downloadText }}
    </el-button>
  </div>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.result {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px dashed $border-color;

  &__title {
    margin-bottom: 10px;
    font-size: 14px;
    font-weight: 600;
  }

  &__list {
    display: flex;
    flex-direction: column;
    gap: 6px;
    margin: 0 0 16px;
    font-size: 12.5px;

    div {
      display: flex;
      justify-content: space-between;
      gap: 12px;
    }

    dt {
      flex: 0 0 auto;
      color: $text-secondary;
    }

    dd {
      margin: 0;
      text-align: right;
      word-break: break-all;
    }
  }
}
</style>
