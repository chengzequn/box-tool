import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { downloadResultFile } from '@/api/tool'
import type { ToolResult } from '@/api/types'
import { useAppStore } from '@/stores/app'

/**
 * 产出文件类工具的通用执行流程：加载配额、提交任务、同步剩余次数与下载。
 *
 * @param toolCode 工具编码，用于配额查询
 */
export function useToolRunner(toolCode: string) {
  const store = useAppStore()
  const running = ref(false)
  const downloading = ref(false)
  const result = ref<ToolResult | null>(null)

  onMounted(() => {
    void store.loadQuota(toolCode)
  })

  /**
   * 执行任务，异常提示由 axios 拦截器统一处理。
   *
   * @param action         提交任务的接口调用
   * @param successMessage 成功提示，缺省为「处理完成」
   */
  async function run(action: () => Promise<ToolResult>, successMessage?: string) {
    running.value = true
    result.value = null
    try {
      const data = await action()
      result.value = data
      store.syncRemainQuota(data.remainQuota)
      void store.loadQuota(toolCode)
      ElMessage.success(successMessage ?? '处理完成')
    } catch {
      // 错误提示已由 axios 拦截器统一处理
    } finally {
      running.value = false
    }
  }

  function reset() {
    result.value = null
  }

  async function download() {
    if (!result.value) {
      return
    }
    downloading.value = true
    try {
      await downloadResultFile(result.value.downloadUrl, result.value.fileName)
    } catch {
      ElMessage.error('下载失败，请重新处理后再试')
    } finally {
      downloading.value = false
    }
  }

  return { running, downloading, result, run, reset, download }
}
