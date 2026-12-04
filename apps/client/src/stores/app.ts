import { defineStore } from 'pinia'

import { checkServerHealth, fetchCatalog, fetchQuota } from '@/api/tool'
import type { QuotaInfo, ToolDefinition } from '@/api/types'

interface AppState {
  tools: ToolDefinition[]
  quota: QuotaInfo | null
  catalogLoading: boolean
  serverOnline: boolean
  initialized: boolean
}

export const useAppStore = defineStore('app', {
  state: (): AppState => ({
    tools: [],
    quota: null,
    catalogLoading: false,
    serverOnline: false,
    initialized: false
  }),

  getters: {
    categories(state): Array<{ code: string; name: string }> {
      const seen = new Map<string, string>()
      state.tools.forEach((tool) => {
        if (!seen.has(tool.categoryCode)) {
          seen.set(tool.categoryCode, tool.categoryName)
        }
      })
      return Array.from(seen.entries()).map(([code, name]) => ({ code, name }))
    },
    enabledTools(state): ToolDefinition[] {
      return state.tools.filter((tool) => tool.status === 'ENABLED')
    }
  },

  actions: {
    /** 初始化：拉取工具目录、配额并探测服务端 */
    async initialize(force = false) {
      if (this.initialized && !force) {
        return
      }
      this.initialized = true
      await Promise.all([this.loadCatalog(), this.loadQuota(), this.probeServer()])
    },

    async loadCatalog() {
      this.catalogLoading = true
      try {
        this.tools = await fetchCatalog()
      } catch {
        // 错误提示已由 axios 拦截器统一处理，这里保持页面可用
      } finally {
        this.catalogLoading = false
      }
    },

    async loadQuota(toolCode = 'image-to-pdf') {
      try {
        this.quota = await fetchQuota(toolCode)
      } catch {
        this.quota = null
      }
    },

    async probeServer() {
      try {
        await checkServerHealth()
        this.serverOnline = true
      } catch {
        this.serverOnline = false
      }
    },

    /** 转换成功后同步剩余次数 */
    syncRemainQuota(remain: number) {
      if (this.quota) {
        this.quota = { ...this.quota, remain }
      }
    }
  }
})
