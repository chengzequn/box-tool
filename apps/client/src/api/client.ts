import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

import { getDeviceId } from '@/utils/device'

import type { CommonResult } from './types'

/** 接口基地址：开发期由 Vite 代理，生产环境可通过 VITE_API_BASE 指向独立域名 */
export const API_BASE = (import.meta.env.VITE_API_BASE ?? '/app-api').replace(/\/$/, '')

const http = axios.create({
  baseURL: API_BASE,
  timeout: 180_000
})

http.interceptors.request.use((config) => {
  config.headers.set('X-Device-Id', getDeviceId())
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error) => {
    ElMessage.error(resolveNetworkMessage(error))
    return Promise.reject(error)
  }
)

/**
 * GET 请求并解包统一响应结构。
 */
export async function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const config: AxiosRequestConfig = { params }
  const response = await http.get<CommonResult<T>>(url, config)
  return unwrap(response.data)
}

/**
 * 以 multipart/form-data 提交并解包统一响应结构。
 */
export async function postForm<T>(url: string, form: FormData): Promise<T> {
  const response = await http.post<CommonResult<T>>(url, form)
  return unwrap(response.data)
}

/**
 * POST JSON 请求并解包统一响应结构。
 */
export async function post<T>(url: string, body?: unknown): Promise<T> {
  const response = await http.post<CommonResult<T>>(url, body)
  return unwrap(response.data)
}

/**
 * 把统一响应转换为业务数据，失败时提示并抛错。
 */
function unwrap<T>(result: CommonResult<T> | undefined): T {
  if (!result || result.code !== 0) {
    const message = result?.msg || '请求失败，请稍后重试'
    ElMessage.error(message)
    throw new Error(message)
  }
  return result.data
}

function resolveNetworkMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.code === 'ECONNABORTED') {
      return '处理超时，请减少图片数量后重试'
    }
    const payload = error.response?.data as { msg?: string } | undefined
    if (payload?.msg) {
      return payload.msg
    }
    if (!error.response) {
      return '无法连接服务端，请确认后端已启动（默认 http://localhost:48080）'
    }
  }
  return '请求失败，请稍后重试'
}
