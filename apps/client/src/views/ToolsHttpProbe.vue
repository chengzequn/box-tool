<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { probeHttp } from '@/api/tool'
import type { HttpProbeRequest, HttpProbeResult, ProbeMethod } from '@/api/types'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { useAppStore } from '@/stores/app'
import { formatBytes } from '@/utils/format'

const TOOL_CODE = 'http-probe'

const store = useAppStore()
const url = ref('https://example.com')
const method = ref<ProbeMethod>('GET')
const followRedirects = ref(true)
const running = ref(false)
const result = ref<HttpProbeResult | null>(null)

const headerRows = computed(() => {
  if (!result.value) {
    return []
  }
  return Object.entries(result.value.headers).map(([name, values]) => ({
    name,
    value: values.join(', ')
  }))
})

const statusType = computed(() => {
  const status = result.value?.status ?? 0
  if (status >= 200 && status < 300) {
    return 'success'
  }
  if (status >= 300 && status < 400) {
    return 'warning'
  }
  return status >= 400 ? 'danger' : 'info'
})

onMounted(() => {
  void store.loadQuota(TOOL_CODE)
})

async function handleRun() {
  if (!url.value.trim()) {
    ElMessage.warning('请填写要探测的地址')
    return
  }
  const request: HttpProbeRequest = {
    url: url.value.trim(),
    method: method.value,
    followRedirects: followRedirects.value
  }
  running.value = true
  result.value = null
  try {
    result.value = await probeHttp(request)
    void store.loadQuota(TOOL_CODE)
    ElMessage.success('探测完成')
  } catch {
    // 错误提示已由 axios 拦截器统一处理
  } finally {
    running.value = false
  }
}
</script>

<template>
  <ToolPanel
    title="HTTP 探测"
    :description="
      followRedirects
        ? '由服务端发起请求并逐跳跟随重定向（最多 5 跳），记录完整状态码与响应头。'
        : '由服务端发起请求，不跟随重定向，直接返回首个响应。'
    "
    tag-text="服务端探测"
  >
    <template #workspace>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="请求地址">
          <el-input v-model="url" placeholder="以 http:// 或 https:// 开头" clearable />
        </el-form-item>
        <el-form-item label="请求方法">
          <el-radio-group v-model="method">
            <el-radio-button value="GET">GET</el-radio-button>
            <el-radio-button value="HEAD">HEAD</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="跟随重定向">
          <el-switch v-model="followRedirects" />
          <span class="form-hint">探测请求由服务端发起，本机不直接访问目标</span>
        </el-form-item>
      </el-form>

      <el-button class="panel-actions" type="primary" size="large" :loading="running" @click="handleRun">
        {{ running ? '探测中…' : '开始探测' }}
      </el-button>

      <div v-if="result" class="net-result">
        <div class="net-result__summary">
          <div class="net-result__status">
            <el-tag :type="statusType" effect="plain" size="small">{{ result.status }}</el-tag>
            <span>{{ result.finalUrl }}</span>
          </div>
          <span class="text-secondary">
            {{ result.elapsedMs }} ms · {{ result.contentType || '未知类型' }} ·
            {{ result.contentLength >= 0 ? formatBytes(result.contentLength) : '长度未知' }}
          </span>
        </div>

        <template v-if="result.redirects.length">
          <h3 class="net-result__title">重定向链路</h3>
          <el-table :data="result.redirects" size="small" border>
            <el-table-column prop="statusCode" label="状态" width="80" />
            <el-table-column prop="fromUrl" label="原地址" show-overflow-tooltip />
            <el-table-column prop="location" label="跳转至" show-overflow-tooltip />
          </el-table>
        </template>

        <h3 class="net-result__title">响应头</h3>
        <el-table :data="headerRows" size="small" border max-height="320">
          <el-table-column prop="name" label="名称" width="200" />
          <el-table-column prop="value" label="值" show-overflow-tooltip />
        </el-table>
      </div>
    </template>
  </ToolPanel>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.net-result {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px dashed $border-color;

  &__summary {
    display: flex;
    flex-direction: column;
    gap: 6px;
    margin-bottom: 14px;
    font-size: 12.5px;
  }

  &__status {
    display: flex;
    align-items: center;
    gap: 8px;
    word-break: break-all;
  }

  &__title {
    margin: 16px 0 10px;
    font-size: 13px;
    font-weight: 600;
  }
}
</style>
