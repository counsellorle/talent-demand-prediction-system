import axios, { type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import http, {
  clearRefreshContext,
  errorText,
  getAccessRoles,
  setAccessToken,
  setRefreshContext,
  unwrap,
  unwrapOptional
} from '@/api/client'

/**
 * 请求层用例（plan.md 11 章 / T-051）。
 *
 * <p>覆盖三处「写错就整站不可用」的行为：401 单次刷新重试、登录自身 401 不得触发续期、
 * 错误文案优先用服务端原因。适配器替换掉真实网络，不启动后端。</p>
 */

type Reply = { status: number; data?: unknown }

let reply: (config: InternalAxiosRequestConfig) => Reply
let calls: InternalAxiosRequestConfig[]

beforeEach(() => {
  calls = []
  reply = () => ({ status: 200, data: { code: '0', message: 'ok', data: {} } })
  http.defaults.adapter = async (config) => {
    calls.push(config)
    const r = reply(config)
    const response = {
      status: r.status,
      statusText: '',
      headers: {},
      config,
      data: r.data ?? {}
    } as AxiosResponse
    // 自定义 adapter 必须自己做状态码判定：axios 的 settle 只在官方 adapter 内部调用，
    // 直接 resolve 一个 4xx 响应会被当成成功（这正是真实客户端不会发生的路径）。
    if (config.validateStatus && !config.validateStatus(r.status)) {
      throw new axios.AxiosError(
        `Request failed with status code ${r.status}`,
        r.status >= 500 ? 'ERR_BAD_RESPONSE' : 'ERR_BAD_REQUEST',
        config,
        {},
        response
      )
    }
    return response
  }
  setAccessToken(null)
  clearRefreshContext()
})

afterEach(() => {
  setAccessToken(null)
  clearRefreshContext()
})

const authHeader = (config?: InternalAxiosRequestConfig): string => String(config?.headers?.Authorization ?? '')

describe('401 刷新与重试', () => {
  it('401 后刷新令牌并重放原请求，只刷新一次', async () => {
    setAccessToken('old-token')
    setRefreshContext('analyst01', 'refresh-1')
    reply = (config) => {
      if (config.url === '/auth/refresh') {
        return { status: 200, data: { code: '0', message: 'ok', data: { accessToken: 'new-token' } } }
      }
      return authHeader(config) === 'Bearer new-token'
        ? { status: 200, data: { code: '0', message: 'ok', data: { ok: true } } }
        : { status: 401, data: { code: 'E401', message: '登录状态已失效' } }
    }

    const resp = await http.get<{ data: { ok: boolean } }>('/reports')
    expect(resp.data.data.ok).toBe(true)
    expect(calls.map(c => c.url)).toEqual(['/reports', '/auth/refresh', '/reports'])
    expect(authHeader(calls[2])).toBe('Bearer new-token')
  })

  it('并发的多个 401 共用同一次刷新', async () => {
    setAccessToken('old-token')
    setRefreshContext('analyst01', 'refresh-1')
    let refreshCount = 0
    reply = (config) => {
      if (config.url === '/auth/refresh') {
        refreshCount += 1
        return { status: 200, data: { code: '0', message: 'ok', data: { accessToken: 'new-token' } } }
      }
      return authHeader(config) === 'Bearer new-token'
        ? { status: 200, data: { code: '0', message: 'ok', data: {} } }
        : { status: 401, data: { code: 'E401' } }
    }

    await Promise.all([http.get('/a'), http.get('/b'), http.get('/c')])
    expect(refreshCount).toBe(1)
  })

  it('刷新失败则清空会话并提示重新登录', async () => {
    setAccessToken('old-token')
    setRefreshContext('analyst01', 'refresh-1')
    reply = (config) =>
      config.url === '/auth/refresh'
        ? { status: 401, data: { code: 'E401', message: '刷新令牌已失效' } }
        : { status: 401, data: { code: 'E401' } }

    await expect(http.get('/reports')).rejects.toThrow('登录状态已失效，请重新登录')
    // 刷新令牌不可用后不应再带令牌重试原请求
    expect(calls.map(c => c.url)).toEqual(['/reports', '/auth/refresh'])
  })

  it('登录接口自身 401 不触发续期，保留后端原文案', async () => {
    reply = () => ({ status: 401, data: { code: 'E401', message: '用户名或口令错误' } })
    await expect(http.post('/auth/login', {})).rejects.toThrow('用户名或口令错误')
    expect(calls.map(c => c.url)).toEqual(['/auth/login'])
  })
})

describe('错误文案优先级', () => {
  it('优先使用服务端给出的具体原因', async () => {
    reply = () => ({ status: 403, data: { code: 'E403', message: '角色[教师]无权限执行[课程更新审批]' } })
    await expect(http.post('/curriculum/approve')).rejects.toThrow('角色[教师]无权限执行[课程更新审批]')
  })

  it('服务端未给文案时回落到错误码通用文案', async () => {
    reply = () => ({ status: 403, data: { code: 'E403', message: '   ' } })
    await expect(http.get('/users')).rejects.toThrow(errorText('E403'))
  })

  it('网络不可用显式提示且不重试', async () => {
    reply = (config) => {
      // 无 response 的失败即网络层失败（与浏览器断网一致）
      throw new axios.AxiosError('Network Error', 'ERR_NETWORK', config, {})
    }
    await expect(http.get('/reports')).rejects.toThrow('网络连接不可用，请检查网络后重试')
    expect(calls).toHaveLength(1)
  })

  it('5xx 最多重试 3 次', async () => {
    reply = () => ({ status: 500, data: { code: 'E500', message: '' } })
    await expect(http.get('/reports')).rejects.toThrow(errorText('E500'))
    expect(calls).toHaveLength(4)
  })

  it('4xx 不重试', async () => {
    reply = () => ({ status: 400, data: { code: 'E400', message: '' } })
    await expect(http.get('/reports')).rejects.toThrow(errorText('E400'))
    expect(calls).toHaveLength(1)
  })
})

describe('响应解包', () => {
  it('业务码非 0 时显式抛错，不返回臆造数据', () => {
    expect(() => unwrap({ data: { code: 'E411', message: '存在未处理的质量问题，禁止用于分析', data: null, traceId: 't-1' } }))
      .toThrow(/E411/)
  })

  it('成功但无数据时 unwrapOptional 返回 null', () => {
    expect(unwrapOptional({ data: { code: '0', message: 'ok', data: null, traceId: 't-2' } })).toBeNull()
  })

  it('成功且有数据时原样返回', () => {
    expect(unwrap({ data: { code: '0', message: 'ok', data: { id: 7 }, traceId: 't-3' } })).toEqual({ id: 7 })
  })
})

describe('角色解析（仅用于前端渲染）', () => {
  it('从内存令牌 payload 解析角色', () => {
    const payload = Buffer.from(JSON.stringify({ sub: 'a', roles: ['DATA_ANALYST'] })).toString('base64url')
    setAccessToken(`h.${payload}.s`)
    expect(getAccessRoles()).toEqual(['DATA_ANALYST'])
  })

  it('令牌缺失或损坏时返回空数组，不抛错', () => {
    expect(getAccessRoles()).toEqual([])
    setAccessToken('not-a-jwt')
    expect(getAccessRoles()).toEqual([])
  })
})
