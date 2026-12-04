<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { checkPorts } from '@/api/tool'
import type { PortCheckRequest, PortCheckResult } from '@/api/types'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { probePortLocal, supportsLocalPort } from '@/platform/tauriNet'
import { useAppStore } from '@/stores/app'

const TOOL_CODE = 'port-check'
const MAX_PORTS = 16

const store = useAppStore()
const host = ref('127.0.0.1')
const portText = ref('80,443,3306,6379')
const timeoutMs = ref(2000)
const running = ref(false)
const result = ref<PortCheckResult | null>(null)
const localMode = ref(false)

const desktop = supportsLocalPort()
const portCount = computed(() => parsePorts(portText.value).ports.length)

onMounted(() => {
  void store.loadQuota(TOOL_CODE)
})

/**
 * 解析逗号/空格分隔的端口列表，非法项直接跳过并返回错误信息。
 *
 * @param input 端口输入
 */
function parsePorts(input: string): { ports: number[]; error: string | null } {
  const tokens = input.split(/[,，\s]+/).filter(Boolean)
  const ports: number[] = []
  for (const token of tokens) {
    const value = Number(token)
    if (!Number.isInteger(value) || value < 1 || value > 65535) {
      return { ports: [], error: `${token} 不是合法端口（1-65535）` }
    }
    if (!ports.includes(value)) {
      ports.push(value)
    }
  }
  if (ports.length === 0) {
    return { ports: [], error: '请填写至少 1 个端口' }
  }
  if (ports.length > MAX_PORTS) {
    return { ports: [], error: `单次最多探测 ${MAX_PORTS} 个端口` }
  }
  return { ports, error: null }
}

async function handleRun() {
  if (!host.value.trim()) {
    ElMessage.warning('请填写目标主机或 IP')
    return
  }
  const parsed = parsePorts(portText.value)
  if (parsed.error) {
    ElMessage.warning(parsed.error)
    return
  }
  const request: PortCheckRequest = {
    host: host.value.trim(),
    ports: parsed.ports,
    timeoutMs: timeoutMs.value
  }
  running.value = true
  result.value = null
  try {
    const local = await probePortLocal(request)
    if (local) {
      result.value = local
      localMode.value = true
      ElMessage.success('本地探测完成')
      return
    }
    result.value = await checkPorts(request)
    localMode.value = false
    void store.loadQuota(TOOL_CODE)
    ElMessage.success('服务端探测完成')
  } catch {
    // 错误提示已由 axios 拦截器统一处理
  } finally {
    running.value = false
  }
}
</script>

<template>
  <ToolPanel
    title="端口检测"
    :description="`单次最多 ${MAX_PORTS} 个端口，逐个做 TCP 连接探测；桌面端在本机直连，网页端由服务端发起。`"
    :tag-text="desktop ? '桌面端 · 本地优先' : '网页端 · 服务端探测'"
    :tag-type="desktop ? 'success' : 'info'"
  >
    <template #workspace>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="目标主机">
          <el-input v-model="host" placeholder="域名或 IP，例如 example.com / 127.0.0.1" clearable />
        </el-form-item>
        <el-form-item label="端口列表">
          <el-input v-model="portText" placeholder="逗号分隔，例如 80,443,8080" clearable />
          <span class="form-hint">已识别 {{ portCount }} 个端口，最多 {{ MAX_PORTS }} 个</span>
        </el-form-item>
        <el-form-item label="单端口超时（毫秒）">
          <el-slider v-model="timeoutMs" :min="200" :max="10000" :step="100" show-input />
        </el-form-item>
      </el-form>

      <el-button class="panel-actions" type="primary" size="large" :loading="running" @click="handleRun">
        {{ running ? '探测中…' : '开始探测' }}
      </el-button>
      <p v-if="desktop" class="form-hint">本地探测失败时会自动回落到服务端接口。</p>

      <div v-if="result" class="net-result">
        <div class="net-result__summary">
          <span>{{ result.host }}</span>
          <span class="text-secondary">总耗时 {{ result.elapsedMs }} ms · {{ localMode ? '本地' : '服务端' }}</span>
        </div>
        <el-table :data="result.results" size="small" border>
          <el-table-column prop="port" label="端口" width="80" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.open ? 'success' : 'info'" size="small" effect="plain">
                {{ row.open ? '开放' : '关闭' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="elapsedMs" label="耗时" width="90">
            <template #default="{ row }">{{ row.elapsedMs }} ms</template>
          </el-table-column>
          <el-table-column prop="message" label="说明" show-overflow-tooltip />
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
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 12px;
    font-size: 12.5px;
  }
}
</style>
