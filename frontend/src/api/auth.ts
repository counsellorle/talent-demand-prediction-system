import http, { setAccessToken, setRefreshContext, unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/**
 * M6 / T-053/054 / ADR-04：认证 API。
 * - 令牌仅存内存（setAccessToken/setRefreshToken），不落 localStorage、不进 URL；
 * - 用户名/口令仅在登录时经请求体传输（HTTPS）。
 */
export interface LoginPayload { username: string; password: string }
export interface TokenPair { accessToken: string; refreshToken: string; expiresInMs: number }

export async function login(payload: LoginPayload): Promise<TokenPair> {
  const res = await http.post<ApiResponse<TokenPair>>('/auth/login', payload)
  const tokens = unwrap(res)
  setAccessToken(tokens.accessToken)
  setRefreshContext(payload.username, tokens.refreshToken)
  return tokens
}

export async function logout(): Promise<void> {
  setAccessToken(null)
  setRefreshContext(null, null)
}
