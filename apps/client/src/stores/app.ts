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

/**
 * 纯客户端工具：全部在浏览器 / WebView 内完成，不请求后端。
 * 若后端目录后来出现相同 code，则以服务端定义为准。
 */
const LOCAL_TOOLS: ToolDefinition[] = [
  {
    code: 'image-badge',
    name: '照片制作徽章',
    categoryCode: 'image',
    categoryName: '图片处理',
    description: '上传一张照片，本地生成圆形 / 圆角方形 / 六边形徽章，可调边框、缩放与文字，导出透明 PNG。',
    icon: 'Medal',
    path: '/tools/image-badge',
    status: 'ENABLED',
    platforms: ['web', 'desktop', 'mobile']
  },
  {
    code: 'image-bead-pattern',
    name: '照片制作拼豆图纸',
    categoryCode: 'image',
    categoryName: '图片处理',
    description: '上传照片生成拼豆网格图纸，自动匹配色号，导出 PNG 图纸与配色清单。',
    icon: 'Grid',
    path: '/tools/image-bead-pattern',
    status: 'ENABLED',
    platforms: ['web', 'desktop', 'mobile']
  }
]

function withLocalTools(tools: ToolDefinition[]): ToolDefinition[] {
  const codes = new Set(tools.map((tool) => tool.code))
  return [...tools, ...LOCAL_TOOLS.filter((tool) => !codes.has(tool.code))]
}

export const useAppStore = defineStore('app', {
  state: (): AppState => ({
    tools: [...LOCAL_TOOLS],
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
        this.tools = withLocalTools(await fetchCatalog())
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
