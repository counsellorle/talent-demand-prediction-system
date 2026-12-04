import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/**
 * M9 大模型配置与用量 API。
 * - 配置支持多套并存，其中一套为「当前生效」；
 * - 密钥一律由后端脱敏返回（形如 sk-****a1b2），前端不回填真值；
 * - 用量来自网关返回的 usage 字段，不做字符数估算。
 */

export interface AiProviderView {
  id: number
  name: string
  provider: string
  baseUrl: string
  /** 脱敏后的密钥，仅用于展示 */
  apiKey: string
  chatModel: string
  embedModel: string | null
  authHeader: string
  authPrefix: string
  temperature: number
  maxTokens: number
  timeoutMs: number
  maxRetries: number
  default: boolean
  enabled: boolean
  remark: string | null
  updatedAt: string | null
}

export interface AiProviderPayload {
  name?: string
  baseUrl?: string
  apiKey?: string
  chatModel?: string
  embedModel?: string
  authHeader?: string
  authPrefix?: string
  temperature?: number
  maxTokens?: number
  timeoutMs?: number
  maxRetries?: number
  enabled?: boolean
  remark?: string
}

export interface AiUsageNameCount {
  name: string
  calls: number
  tokens: number
}

export interface AiUsageRow {
  providerName: string | null
  model: string | null
  scene: string | null
  promptTokens: number
  completionTokens: number
  totalTokens: number
  latencyMs: number
  success: boolean
  errorCode: string | null
  operator: string | null
  createdAt: string | null
}

export interface AiUsageSummary {
  days: number
  calls: number
  successCalls: number
  successRate: number | null
  promptTokens: number
  completionTokens: number
  totalTokens: number
  avgLatencyMs: number
  todayCalls: number
  todayTokens: number
  byModel: AiUsageNameCount[]
  byScene: AiUsageNameCount[]
  trend: Array<{ date: string; calls: number; tokens: number }>
  recent: AiUsageRow[]
}

export interface AiEffective {
  name: string
  model: string
  baseUrl: string
  usable: boolean
  keyMasked: string
  fromDatabase: boolean
}

export interface AiOverview {
  effective: AiEffective
  providers: AiProviderView[] | null
  usage: AiUsageSummary
  canConfig: boolean
}

export async function queryAiOverview(days = 30): Promise<AiOverview> {
  const resp = await http.get<ApiResponse<AiOverview>>('/ai/overview', { params: { days } })
  return unwrap(resp)
}

export async function createAiProvider(payload: AiProviderPayload): Promise<AiProviderView> {
  const resp = await http.post<ApiResponse<AiProviderView>>('/ai/providers', payload)
  return unwrap(resp)
}

export async function updateAiProvider(id: number, payload: AiProviderPayload): Promise<AiProviderView> {
  const resp = await http.put<ApiResponse<AiProviderView>>(`/ai/providers/${id}`, payload)
  return unwrap(resp)
}

export async function deleteAiProvider(id: number): Promise<string> {
  const resp = await http.delete<ApiResponse<string>>(`/ai/providers/${id}`)
  return unwrap(resp)
}

export async function setDefaultAiProvider(id: number): Promise<AiProviderView> {
  const resp = await http.post<ApiResponse<AiProviderView>>(`/ai/providers/${id}/default`)
  return unwrap(resp)
}

export interface AiTestResult {
  provider: string
  model: string
  success: boolean
  latencyMs: number
  message: string
  reply?: string
}

export async function testAiProvider(id: number): Promise<AiTestResult> {
  const resp = await http.post<ApiResponse<AiTestResult>>(`/ai/providers/${id}/test`, null, {
    timeout: 60000
  })
  return unwrap(resp)
}
