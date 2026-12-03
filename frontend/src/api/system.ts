import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** M6 / T-058 系统管理 API：审计日志、审计导出、用户与角色（REQ-17/18 / AC-25/30/31）。 */

export interface AuditLog {
  id: number
  actor: string
  operation: string
  detail: string
  result: string
  traceId: string
  timestamp: string
}

/** 审计日志查询（只读，角色由后端 JWT 令牌解析，前端不传 role）。 */
export async function queryAuditLogs(): Promise<AuditLog[]> {
  const resp = await http.get<ApiResponse<AuditLog[]>>('/audit/logs')
  return unwrap(resp)
}

/** 审计报表导出（CSV，非 JSON 响应，显式取 blob）。 */
export async function exportAuditLogs(): Promise<Blob> {
  const resp = await http.post<Blob>('/audit/export', undefined, { responseType: 'blob' })
  return resp.data
}

/** 角色列表（系统管理员/安全管理员可见；Role 由后端 JWT 解析）。 */
export async function queryRoles(): Promise<string[]> {
  const resp = await http.get<ApiResponse<string[]>>('/roles')
  return unwrap(resp)
}

/** 用户列表（系统管理员可见；后端当前返回空列表，如实展示不伪造）。 */
export async function queryUsers(): Promise<unknown[]> {
  const resp = await http.get<ApiResponse<unknown[]>>('/users')
  return unwrap(resp)
}
