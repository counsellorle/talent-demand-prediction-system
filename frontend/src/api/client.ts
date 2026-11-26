import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios'
import type { ApiResponse } from '@/types/api'

/**
 * 类型化 Axios 客户端（ADR-06）。
 * - 访问令牌仅存内存，不落 localStorage（ADR-04）
 * - 401 自动调用刷新端点并重试原请求（ADR-04）
 * - 4xx 不重试、5xx 自动重试最多 3 次、fetch 失败显式抛错（plan.md 11章）
 * - 三态：加载态由调用方管理，空态不得用空数组冒充数据，错误态显式抛出
 */

interface RetryConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
  _retryCount?: number
}

let accessToken: string | null = null
let refreshing: Promise<string> | null = null

export function setAccessToken(token: string | null): void {
  accessToken = token
}

export function getAccessToken(): string | null {
  return accessToken
}

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

async function refreshAccessToken(): Promise<string> {
  const { data } = await axios.post<ApiResponse<{ accessToken: string }>>(
    '/api/v1/auth/refresh',
    {},
    { withCredentials: true }
  )
  if (data.code !== '0' || !data.data?.accessToken) {
    throw new Error('refresh failed')
  }
  setAccessToken(data.data.accessToken)
  return data.data.accessToken
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const config = error.config as RetryConfig | undefined
    if (!config) throw error

    const status = error.response?.status

    if (status === 401 && !config._retry) {
      config._retry = true
      try {
        if (!refreshing) refreshing = refreshAccessToken().finally(() => { refreshing = null })
        const token = await refreshing
        config.headers.Authorization = `Bearer ${token}`
        return http.request(config)
      } catch {
        setAccessToken(null)
        throw error
      }
    }

    const count = config._retryCount ?? 0
    if (status !== undefined && status >= 500 && status < 600 && count < 3) {
      config._retryCount = count + 1
      return http.request(config)
    }

    throw error
  }
)

/** 解包统一响应；业务码非 0 时显式抛错，不返回臆造结果（失败显式） */
export function unwrap<T>(response: { data: ApiResponse<T> }): T {
  const body = response.data
  if (body.code !== '0' || body.data === null) {
    throw new Error(`[${body.code}] ${body.message}`)
  }
  return body.data
}

export default http
