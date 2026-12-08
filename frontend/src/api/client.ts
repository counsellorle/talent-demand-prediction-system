import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios'
import type { ApiResponse } from '@/types/api'

/**
 * 类型化 Axios 客户端（ADR-06 / T-050 / T-051）。
 * - Base URL 走环境变量 VITE_API_BASE_URL，禁止硬编码（ADR-06）；
 * - 访问令牌仅存内存，不落 localStorage（ADR-04）；
 * - 401 自动刷新并重试原请求（单次）；
 * - 4xx 不重试、5xx 自动重试最多 3 次、network 失败显式离线提示（plan.md 11章）；
 * - 错误码映射可读文案，解包失败显式抛错，不返回臆造结果（失败显式）。
 */

interface RetryConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
  _retryCount?: number
}

let accessToken: string | null = null
let refreshToken: string | null = null
let authUsername: string | null = null
let refreshing: Promise<string> | null = null

export function setAccessToken(token: string | null): void {
  accessToken = token
}

export function getAccessToken(): string | null {
  return accessToken
}

/** M6 / T-054：刷新令牌与用户名仅存内存（ADR-04，不落 localStorage/URL）。 */
export function setRefreshContext(username: string | null, token: string | null): void {
  authUsername = username
  refreshToken = token
}
export function clearRefreshContext(): void {
  authUsername = null
  refreshToken = null
}

/** 当前登录账号（仅内存，用于顶栏展示；不参与鉴权判定）。 */
export function getAuthUsername(): string | null {
  return authUsername
}

/**
 * T-052（P1 修订）：外部 API Key 不再由浏览器持有。
 * 修复前 VITE_API_KEY 会被 Vite 静态编进 bundle，等于把密钥公开给所有访客；
 * 外部 API 只应由服务端/脚本携带 X-API-Key 调用。浏览器端一律走 Bearer 令牌。
 */

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

async function refreshAccessToken(): Promise<string> {
  if (!refreshToken || !authUsername) {
    throw new Error('无刷新令牌，请重新登录')
  }
  // 走类型化 http 客户端（继承 baseURL 与 trace 头）；刷新令牌与用户名仅内存传递
  const { data } = await http.post<ApiResponse<{ accessToken: string }>>(
    '/auth/refresh',
    { username: authUsername, refreshToken }
  )
  if (data.code !== '0' || !data.data?.accessToken) {
    throw new Error('refresh failed')
  }
  setAccessToken(data.data.accessToken)
  return data.data.accessToken
}

/** 错误码 → 可读文案（T-051）：客户端只见规范错误，不暴露堆栈（ADR-09）。 */
const ERROR_MESSAGES: Record<string, string> = {
  'E400': '请求参数有误，请检查后重试',
  'E401': '登录状态已失效，请重新登录',
  'E403': '无权访问该资源',
  'E404': '请求的数据不存在',
  'E410': '数据来源信息缺失，无法完成操作',
  'E411': '存在未处理的质量问题，禁止用于分析',
  'E412': '数据源非合法公开来源，已被拒绝',
  'E500': '服务暂时不可用，请稍后重试',
  'E501': '智能分析服务超时，请稍后重试',
  'E502': '智能分析结果异常，请稍后重试',
  'E900': '系统配置异常，请联系管理员'
}

export function errorText(code: string, fallback?: string): string {
  return ERROR_MESSAGES[code] ?? fallback ?? '操作失败，请稍后重试'
}

/** 网络失败（无响应）显式离线提示，不静默重试（T-051）。 */
function isNetworkError(error: AxiosError): boolean {
  return error.response === undefined && !axios.isCancel(error)
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const config = error.config as RetryConfig | undefined
    if (!config) throw error

    // 网络/离线失败：显式提示，不重试（避免离线时无意义重试）
    if (isNetworkError(error)) {
      error.message = '网络连接不可用，请检查网络后重试'
      throw error
    }

    const status = error.response?.status
    const url = config.url ?? ''

    // 登录/刷新本身返回 401 属于「凭证错误」，不能触发续期（否则会盖掉"用户名或口令错误"）
    const isAuthEndpoint = url.includes('/auth/login') || url.includes('/auth/refresh')

    // 401：单次刷新重试（并发共享同一刷新 Promise）
    if (status === 401 && !config._retry && !isAuthEndpoint) {
      config._retry = true
      try {
        if (!refreshing) refreshing = refreshAccessToken().finally(() => { refreshing = null })
        const token = await refreshing
        config.headers.Authorization = `Bearer ${token}`
        return http.request(config)
      } catch {
        setAccessToken(null)
        clearRefreshContext()
        error.message = errorText('E401')
        throw error
      }
    }

    // 5xx：最多重试 3 次；4xx：显式不重试
    const count = config._retryCount ?? 0
    if (status !== undefined && status >= 500 && status < 600 && count < 3) {
      config._retryCount = count + 1
      return http.request(config)
    }

    // 后端已按错误码返回真实 HTTP 状态码（401/403/404/400/422/5xx）；
    // 文案优先用服务端给出的具体原因（如"角色[教师]无权限执行[课程更新审批]"），
    // 缺省时回落到通用文案，避免把具体问题说成"操作失败"。
    const code = error.response?.data?.code
    const serverMessage = error.response?.data?.message
    if (code) {
      error.message = serverMessage && serverMessage.trim()
        ? serverMessage
        : errorText(code)
    }
    throw error
  }
)

/** 解包统一响应；业务码非 0 时显式抛错，不返回臆造结果（失败显式）。 */
export function unwrap<T>(response: { data: ApiResponse<T> }): T {
  const body = response.data
  if (body.code !== '0' || body.data === null) {
    throw new Error(`[${body.code}] ${errorText(body.code, body.message)}`)
  }
  return body.data
}

/**
 * 解包可为空响应：code=0 时原样返回 data（含 null）。
 * 用于「业务成功但无数据」的查询端点（如预测快照未生成），由调用方显式渲染空态，
 * 不把 null 误判为失败（否则无数据时页面会显示「加载失败」）。
 */
export function unwrapOptional<T>(response: { data: ApiResponse<T | null> }): T | null {
  const body = response.data
  if (body.code !== '0') {
    throw new Error(`[${body.code}] ${errorText(body.code, body.message)}`)
  }
  return body.data
}

/** 从内存访问令牌解析角色（JWT payload.roles），用于前端按权限渲染菜单/页签；不做鉴权判定。 */
export function getAccessRoles(): string[] {
  if (!accessToken) return []
  try {
    const payload = accessToken.split('.')[1]
    if (!payload) return []
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
    const json = decodeURIComponent(
      atob(base64).split('').map(c => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2)).join('')
    )
    const obj = JSON.parse(json) as { roles?: unknown }
    return Array.isArray(obj.roles) ? obj.roles.map(String) : []
  } catch {
    return []
  }
}

export default http
