<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { lookupDns } from '@/api/tool'
import type { DnsLookupRequest, DnsLookupResult, DnsRecordType } from '@/api/types'
import ToolPanel from '@/components/tool/ToolPanel.vue'
import { dnsLookupLocal, supportsLocalDns } from '@/platform/tauriNet'
import { useAppStore } from '@/stores/app'

const TOOL_CODE = 'dns-lookup'

const RECORD_TYPES: Array<{ value: DnsRecordType; label: string }> = [
  { value: 'A', label: 'A（IPv4 地址）' },
  { value: 'AAAA', label: 'AAAA（IPv6 地址）' },
  { value: 'CNAME', label: 'CNAME（别名）' },
  { value: 'MX', label: 'MX（邮件交换）' },
  { value: 'TXT', label: 'TXT（文本记录）' },
  { value: 'NS', label: 'NS（域名服务器）' }
]

const store = useAppStore()
const domain = ref('example.com')
const recordType = ref<DnsRecordType>('A')
const running = ref(false)
const result = ref<DnsLookupResult | null>(null)
const localMode = ref(false)

const localSupported = computed(() => supportsLocalDns(recordType.value))

onMounted(() => {
  void store.loadQuota(TOOL_CODE)
})

async function handleRun() {
  if (!domain.value.trim()) {
    ElMessage.warning('请填写要查询的域名')
    return
  }
  const request: DnsLookupRequest = { domain: domain.value.trim(), recordType: recordType.value }
  running.value = true
  result.value = null
  try {
    const local = await dnsLookupLocal(request)
    if (local) {
      result.value = local
      localMode.value = true
      ElMessage.success('本地解析完成')
      return
    }
    result.value = await lookupDns(request)
    localMode.value = false
    void store.loadQuota(TOOL_CODE)
    ElMessage.success('服务端解析完成')
  } catch {
    // 错误提示已由 axios 拦截器统一处理
  } finally {
    running.value = false
  }
}
</script>

<template>
  <ToolPanel
    title="DNS 查询"
    :description="
      localSupported
        ? '桌面端 A / AAAA 记录在本机解析，其余记录类型由服务端查询。'
        : '记录由服务端解析（JNDI），支持 A、AAAA、CNAME、MX、TXT、NS。'
    "
    :tag-text="localSupported ? '桌面端 · 本地优先' : '服务端查询'"
    :tag-type="localSupported ? 'success' : 'info'"
  >
    <template #workspace>
      <el-form label-position="top" class="settings-form">
        <el-form-item label="域名">
          <el-input v-model="domain" placeholder="例如 example.com" clearable />
        </el-form-item>
        <el-form-item label="记录类型">
          <el-select v-model="recordType">
            <el-option v-for="item in RECORD_TYPES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <span v-if="!localSupported" class="form-hint">该记录类型由服务端发起查询</span>
        </el-form-item>
      </el-form>

      <el-button class="panel-actions" type="primary" size="large" :loading="running" @click="handleRun">
        {{ running ? '查询中…' : '开始查询' }}
      </el-button>

      <div v-if="result" class="net-result">
        <div class="net-result__summary">
          <span>{{ result.domain }} · {{ result.recordType }}</span>
          <span class="text-secondary">耗时 {{ result.elapsedMs }} ms · {{ localMode ? '本地' : '服务端' }}</span>
        </div>
        <ul class="record-list">
          <li v-for="(record, index) in result.records" :key="`${record}-${index}`" class="record-list__item">
            {{ record }}
          </li>
        </ul>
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

.record-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;

  &__item {
    padding: 8px 10px;
    border: 1px solid $border-color;
    border-radius: $radius-md;
    background: #fbfcff;
    font-family: 'JetBrains Mono', Consolas, monospace;
    font-size: 12.5px;
    word-break: break-all;
  }
}
</style>
