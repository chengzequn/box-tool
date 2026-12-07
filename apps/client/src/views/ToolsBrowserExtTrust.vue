<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { applyBrowserExtTrust, fetchBrowserExtTrustStatus } from '@/api/tool'
import { isTauri } from '@/platform/runtime'
import type {
  BrowserPolicyAction,
  BrowserPolicyResult,
  BrowserPolicyStatus,
  BrowserTarget,
  PolicyScope
} from '@/api/types'
import ToolPanel from '@/components/tool/ToolPanel.vue'

const ID_PATTERN = /^[a-p]{32}$/
const MAX_IDS = 20

const browser = ref<BrowserTarget>('BOTH')
const scope = ref<PolicyScope>('MACHINE')
const action = ref<BrowserPolicyAction>('ALLOW')
const blockOthers = ref(false)
const idText = ref('')
const running = ref(false)
const result = ref<BrowserPolicyResult | null>(null)
const chromeStatus = ref<BrowserPolicyStatus | null>(null)
const edgeStatus = ref<BrowserPolicyStatus | null>(null)
const statusLoading = ref(false)

const isWindows = computed(() => /windows/i.test(navigator.userAgent))

/** 桌面端（Tauri）：策略读写全部由本地 Rust 完成，不依赖后端 */
const isDesktop = isTauri()

/** 解析输入框中的扩展 ID，支持中英文逗号、分号与空白分隔。 */
const parsed = computed<{ ids: string[]; invalid: string[] }>(() => {
  const ids: string[] = []
  const invalid: string[] = []
  const tokens = idText.value.split(/[,，;；\s]+/).filter(Boolean)
  for (const token of tokens) {
    const id = token.trim().toLowerCase()
    if (!id) {
      continue
    }
    if (!ID_PATTERN.test(id)) {
      if (!invalid.includes(id)) {
        invalid.push(id)
      }
      continue
    }
    if (!ids.includes(id)) {
      ids.push(id)
    }
  }
  return { ids, invalid }
})

const parsedIds = computed(() => parsed.value.ids)
const invalidIds = computed(() => parsed.value.invalid)
const statuses = computed(() => [chromeStatus.value, edgeStatus.value].filter(Boolean) as BrowserPolicyStatus[])

const actionLabel = computed(() => (action.value === 'REMOVE' ? '移除信任' : '写入信任'))
const scopeLabel = computed(() => (scope.value === 'MACHINE' ? '本机（所有用户）' : '当前用户'))

onMounted(() => {
  void refreshStatus()
})

watch(scope, () => {
  void refreshStatus()
})

/** 读取 Chrome / Edge 当前的策略键内容。 */
async function refreshStatus() {
  if (!isWindows.value) {
    chromeStatus.value = null
    edgeStatus.value = null
    return
  }
  statusLoading.value = true
  try {
    const [chrome, edge] = await Promise.allSettled([
      fetchBrowserExtTrustStatus('CHROME', scope.value),
      fetchBrowserExtTrustStatus('EDGE', scope.value)
    ])
    chromeStatus.value = chrome.status === 'fulfilled' ? chrome.value : null
    edgeStatus.value = edge.status === 'fulfilled' ? edge.value : null
  } finally {
    statusLoading.value = false
  }
}

/** 写入或移除扩展信任策略。 */
async function handleRun() {
  if (!isWindows.value) {
    ElMessage.warning('浏览器策略写入依赖 Windows 注册表，请在 Windows 本机使用')
    return
  }
  if (invalidIds.value.length > 0) {
    ElMessage.warning(`扩展 ID 不合法：${invalidIds.value[0]}（应为 32 位 a-p 字符）`)
    return
  }
  if (parsedIds.value.length === 0) {
    ElMessage.warning('请粘贴至少一个扩展 ID')
    return
  }
  if (parsedIds.value.length > MAX_IDS) {
    ElMessage.warning(`单次最多处理 ${MAX_IDS} 个扩展 ID`)
    return
  }

  running.value = true
  result.value = null
  try {
    result.value = await applyBrowserExtTrust({
      extensionIds: parsedIds.value,
      browser: browser.value,
      scope: scope.value,
      action: action.value,
      blockOthers: blockOthers.value
    })
    ElMessage.success(result.value.message)
    await refreshStatus()
  } catch {
    // 错误提示已由 axios 拦截器统一处理
  } finally {
    running.value = false
  }
}

/** 从某个浏览器的白名单中移除单个扩展。 */
async function handleRemove(browserCode: string, id: string) {
  const target: BrowserTarget = toBrowserTarget(browserCode)
  const label = target === 'CHROME' ? 'Chrome' : 'Edge'
  try {
    await ElMessageBox.confirm(`从 ${label} 的白名单移除 ${id}？`, '移除信任', {
      type: 'warning',
      confirmButtonText: '移除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  running.value = true
  result.value = null
  try {
    result.value = await applyBrowserExtTrust({
      extensionIds: [id],
      browser: target,
      scope: scope.value,
      action: 'REMOVE',
      blockOthers: false
    })
    ElMessage.success(`已从 ${label} 移除 ${id}`)
    await refreshStatus()
  } catch {
    // 错误提示已由 axios 拦截器统一处理
  } finally {
    running.value = false
  }
}

/** 把后端返回的浏览器标识（"Chrome" / "CHROME" / "Edge" 等）归一化为 BrowserTarget。 */
function toBrowserTarget(value: string): BrowserTarget {
  return /chrome/i.test(value) ? 'CHROME' : 'EDGE'
}

function browserName(code: string) {
  return toBrowserTarget(code) === 'CHROME' ? 'Chrome' : 'Edge'
}
</script>

<template>
  <ToolPanel
    title="浏览器插件信任"
    description="把解压版扩展的 ID 写入 Chrome / Edge 组策略白名单，避免被浏览器判定为不受信任而停用。粘贴 ID 后点一次按钮即可。"
    :tag-text="isWindows ? (isDesktop ? '本地处理 · 需管理员授权' : 'Windows · 需管理员授权') : '仅 Windows'"
    :tag-type="isWindows ? 'success' : 'warning'"
  >
    <template #workspace>
      <el-alert
        v-if="!isWindows"
        type="warning"
        show-icon
        :closable="false"
        title="该工具通过 Windows 注册表写入浏览器策略，当前系统不支持。"
      />
      <el-alert
        v-else
        type="info"
        show-icon
        :closable="false"
        title="写入时若弹出 UAC 授权窗口，请选择「是」；完成后重启浏览器或到策略页重新加载。"
      />

      <el-form label-position="top" class="settings-form ext-form">
        <el-form-item label="扩展 ID">
          <el-input
            v-model="idText"
            type="textarea"
            :rows="4"
            resize="vertical"
            placeholder="从 chrome://extensions 或 edge://extensions 复制 ID，可一次粘贴多个，用逗号、空格或换行分隔"
          />
          <span class="form-hint">
            已识别 {{ parsedIds.length }} 个有效 ID<span v-if="invalidIds.length">，{{ invalidIds.length }} 个格式不正确</span>，单次最多 {{ MAX_IDS }} 个
          </span>
          <div v-if="parsedIds.length" class="id-preview">
            <el-tag v-for="id in parsedIds" :key="id" size="small" effect="plain" type="info">{{ id }}</el-tag>
          </div>
        </el-form-item>

        <el-form-item label="操作">
          <el-radio-group v-model="action">
            <el-radio-button value="ALLOW">写入信任</el-radio-button>
            <el-radio-button value="REMOVE">移除信任</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="目标浏览器">
          <el-radio-group v-model="browser">
            <el-radio-button value="BOTH">Chrome + Edge</el-radio-button>
            <el-radio-button value="CHROME">仅 Chrome</el-radio-button>
            <el-radio-button value="EDGE">仅 Edge</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="写入位置">
          <el-radio-group v-model="scope">
            <el-radio-button value="MACHINE">本机（所有用户）</el-radio-button>
            <el-radio-button value="USER">当前用户</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item>
          <el-checkbox v-model="blockOthers">
            {{ action === 'REMOVE' ? '同时撤销「阻止白名单以外的扩展」' : '同时阻止白名单以外的扩展（可选）' }}
          </el-checkbox>
        </el-form-item>
      </el-form>

      <el-button
        class="panel-actions"
        type="primary"
        size="large"
        :loading="running"
        :disabled="!isWindows"
        @click="handleRun"
      >
        {{ running ? '正在写入注册表…' : `${actionLabel}（${scopeLabel}）` }}
      </el-button>

      <div v-if="result" class="policy-result">
        <el-alert :title="result.message" type="success" show-icon :closable="false" />
        <div v-for="entry in result.entries" :key="entry.keyPath" class="policy-result__entry">
          <div class="policy-result__head">
            <strong>{{ entry.browser }}</strong>
            <span class="text-secondary">{{ entry.hive }}</span>
            <el-tag v-if="entry.blockedOthers" size="small" type="warning" effect="plain">已阻止其他扩展</el-tag>
          </div>
          <div class="policy-result__key">{{ entry.keyPath }}</div>
          <div class="policy-result__line">
            <span class="text-secondary">新增：</span>
            <span v-if="entry.added.length === 0" class="text-secondary">无</span>
            <el-tag v-for="id in entry.added" :key="`add-${id}`" size="small" type="success" effect="plain">{{ id }}</el-tag>
          </div>
          <div class="policy-result__line">
            <span class="text-secondary">移除：</span>
            <span v-if="entry.removed.length === 0" class="text-secondary">无</span>
            <el-tag v-for="id in entry.removed" :key="`rm-${id}`" size="small" type="danger" effect="plain">{{ id }}</el-tag>
          </div>
        </div>
      </div>
    </template>

    <template #settings>
      <div class="settings-head">
        <h2 class="panel-title">当前策略</h2>
        <el-button link type="primary" :loading="statusLoading" @click="refreshStatus">刷新</el-button>
      </div>

      <div v-for="item in statuses" :key="item.browser" class="status-card">
        <div class="status-card__head">
          <strong>{{ browserName(item.browser) }}</strong>
          <span class="text-secondary">{{ item.allowlist.length }} 个白名单</span>
        </div>
        <div class="status-card__key">{{ item.keyPath }}</div>
        <div v-if="item.allowlist.length === 0" class="text-secondary status-card__empty">白名单为空</div>
        <ul v-else class="status-card__list">
          <li v-for="(id, index) in item.allowlist" :key="`${id}-${index}`">
            <span>{{ id }}</span>
            <el-button link type="danger" :disabled="running" @click="handleRemove(item.browser, id)">
              移除
            </el-button>
          </li>
        </ul>
        <div v-if="item.blocklist.includes('*')" class="status-card__block">
          <el-tag size="small" type="warning" effect="plain">正在阻止白名单以外的扩展</el-tag>
        </div>
      </div>

      <el-empty v-if="!statusLoading && statuses.length === 0" description="暂无策略数据" :image-size="64" />

      <el-divider />

      <h2 class="panel-title">使用说明</h2>
      <ol class="tip-list">
        <li>打开 <code>chrome://extensions</code> 或 <code>edge://extensions</code>，开启「开发者模式」。</li>
        <li>在扩展卡片上复制 32 位 ID（只包含 a-p 字母）。</li>
        <li>粘贴到左侧输入框，点「写入信任」，UAC 弹窗选择「是」。</li>
        <li>完全退出浏览器后重新打开，或到策略页点「重新加载政策」。</li>
        <li>Chrome 137 及以上仍需保持「开发者模式」开启，否则解压版扩展会被停用。</li>
      </ol>
      <p class="form-hint">
        Chrome 键：<code>SOFTWARE\Policies\Google\Chrome\ExtensionInstallAllowlist</code><br />
        Edge 键：<code>SOFTWARE\Policies\Microsoft\Edge\ExtensionInstallAllowlist</code>
      </p>
    </template>
  </ToolPanel>
</template>

<style scoped lang="scss">
@use '@/styles/var' as *;

.ext-form {
  margin-top: 16px;
}

.id-preview {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.policy-result {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px dashed $border-color;

  &__entry {
    margin-top: 14px;
    padding: 12px 14px;
    border: 1px solid $border-color;
    border-radius: $radius-md;
    background: #fbfcff;
  }

  &__head {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-bottom: 6px;
    font-size: 13px;
  }

  &__key {
    margin-bottom: 8px;
    font-family: 'JetBrains Mono', Consolas, monospace;
    font-size: 11.5px;
    color: $text-secondary;
    word-break: break-all;
  }

  &__line {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
    margin-top: 6px;
    font-size: 12.5px;
  }
}

.settings-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.status-card {
  margin-bottom: 14px;
  padding: 12px 14px;
  border: 1px solid $border-color;
  border-radius: $radius-md;

  &__head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 8px;
    font-size: 13px;
  }

  &__key {
    margin: 6px 0 10px;
    font-family: 'JetBrains Mono', Consolas, monospace;
    font-size: 11px;
    color: $text-secondary;
    word-break: break-all;
  }

  &__empty {
    font-size: 12.5px;
  }

  &__list {
    max-height: 180px;
    margin: 0;
    padding: 0;
    overflow-y: auto;
    list-style: none;

    li {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      padding: 5px 0;
      border-bottom: 1px dashed $border-color;
      font-family: 'JetBrains Mono', Consolas, monospace;
      font-size: 11.5px;
      word-break: break-all;

      &:last-child {
        border-bottom: none;
      }
    }
  }

  &__block {
    margin-top: 8px;
  }
}

.tip-list {
  margin: 0;
  padding-left: 18px;
  font-size: 12.5px;
  line-height: 1.9;
  color: $text-secondary;

  code {
    padding: 1px 4px;
    border-radius: 4px;
    background: rgba(61, 107, 255, 0.08);
    color: $primary;
    font-family: 'JetBrains Mono', Consolas, monospace;
  }
}
</style>
