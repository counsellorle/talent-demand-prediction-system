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

/** 系统账号（脱敏）：只含用户名、角色与状态，不含口令或摘要。 */
export interface UserView {
  username: string
  role: string | null
  roleLabel: string | null
  status: string
}

/** 用户列表（系统管理员可见；账号来源 AUTH_ACCOUNTS，生产可替换为统一认证）。 */
export async function queryUsers(): Promise<UserView[]> {
  const resp = await http.get<ApiResponse<UserView[]>>('/users')
  return unwrap(resp)
}

/** M9：账号管理（系统管理员专用）。账号落库后可在页面增删改，无需改 .env 重启。 */
export interface AccountRecord {
  id: number
  username: string
  role: string
  roleLabel: string
  status: 'ENABLED' | 'DISABLED' | string
  source: 'DB' | 'ENV' | string
  remark: string | null
  lastLoginAt: string | null
  createdAt: string | null
}

export interface AccountPayload {
  username?: string
  password?: string
  role?: string
  status?: string
  remark?: string
}

export async function queryAccounts(): Promise<AccountRecord[]> {
  const resp = await http.get<ApiResponse<AccountRecord[]>>('/accounts')
  return unwrap(resp)
}

export async function createAccount(payload: AccountPayload): Promise<AccountRecord> {
  const resp = await http.post<ApiResponse<AccountRecord>>('/accounts', payload)
  return unwrap(resp)
}

export async function updateAccount(id: number, payload: AccountPayload): Promise<AccountRecord> {
  const resp = await http.put<ApiResponse<AccountRecord>>(`/accounts/${id}`, payload)
  return unwrap(resp)
}

export async function deleteAccount(id: number): Promise<string> {
  const resp = await http.delete<ApiResponse<string>>(`/accounts/${id}`)
  return unwrap(resp)
}
