import { beforeEach, describe, expect, it } from 'vitest'
import { setAccessToken } from '@/api/client'
import {
  can,
  canAny,
  firstAllowedPath,
  landingPath,
  PAGE_ACCESS,
  permsFor,
  ROLE_HOME
} from '@/utils/perm'

/**
 * 权限映射用例。
 *
 * <p>前端权限只决定「按钮/菜单是否可见」，拦截在后端；但它与后端 RbacPolicy 必须同源，
 * 一旦偏离，用户会看到「点了就 403」的按钮。这些用例锚定的是 spec.md 4.2 权限矩阵与
 * REQ-16（报告编制者必须能导出）这两处已确认口径，后端同名用例在 RbacPolicyTest。</p>
 */

/** 伪造只含角色声明的令牌：前端只解析 payload.roles，不校验签名（鉴权在后端）。 */
function loginAs(...roles: string[]): void {
  const payload = Buffer.from(JSON.stringify({ roles })).toString('base64url')
  setAccessToken(`header.${payload}.signature`)
}

beforeEach(() => {
  setAccessToken(null)
})

describe('spec 4.2 三员分立', () => {
  it('系统管理员不持有任何业务查看权限', () => {
    loginAs('SYSTEM_ADMIN')
    expect(can('USER_MANAGE')).toBe(true)
    expect(can('ANALYSIS_VIEW')).toBe(false)
    expect(can('PREDICTION_VIEW')).toBe(false)
  })

  it('审计员只读审计日志与导出', () => {
    loginAs('AUDITOR')
    expect(permsFor(['AUDITOR'])).toEqual(
      expect.arrayContaining(['AUDIT_LOG_VIEW', 'AUDIT_EXPORT'])
    )
    expect(can('ANALYSIS_VIEW')).toBe(false)
    expect(can('REPORT_COMPILE')).toBe(false)
  })

  it('三员均不持有报告导出权限', () => {
    for (const role of ['SYSTEM_ADMIN', 'SECURITY_ADMIN', 'AUDITOR']) {
      expect(permsFor([role])).not.toContain('REPORT_EXPORT')
    }
  })
})

describe('REQ-16 报告编制者必须能导出', () => {
  it('数据分析员同时具备报告编制与导出', () => {
    loginAs('DATA_ANALYST')
    expect(can('REPORT_COMPILE')).toBe(true)
    expect(can('REPORT_EXPORT')).toBe(true)
  })

  it('报告导出与资源下载是两项独立权限', () => {
    // 专业负责人两者都有；教师也有；但数据分析员只有导出、无课程资源下载
    expect(permsFor(['PROFESSIONAL_LEAD'])).toEqual(
      expect.arrayContaining(['REPORT_EXPORT', 'RESOURCE_DOWNLOAD'])
    )
    expect(permsFor(['DATA_ANALYST'])).toContain('REPORT_EXPORT')
    expect(permsFor(['DATA_ANALYST'])).not.toContain('RESOURCE_DOWNLOAD')
  })

  it('数据分析员不能审批课程变更与业务数据', () => {
    loginAs('DATA_ANALYST')
    expect(can('COURSE_UPDATE_APPROVE')).toBe(false)
    expect(can('BUSINESS_DATA_APPROVE')).toBe(false)
    expect(can('COURSE_UPDATE_SUBMIT')).toBe(false)
  })
})

describe('多角色与权限并集', () => {
  it('多角色权限取并集且不重复', () => {
    const perms = permsFor(['TEACHER', 'AUDITOR'])
    expect(perms).toContain('COURSE_UPDATE_SUBMIT')
    expect(perms).toContain('AUDIT_LOG_VIEW')
    expect(new Set(perms).size).toBe(perms.length)
  })

  it('未知角色不授予任何权限', () => {
    expect(permsFor(['UNKNOWN_ROLE'])).toEqual([])
    loginAs('UNKNOWN_ROLE')
    expect(canAny(['ANALYSIS_VIEW', 'AI_CONFIG'])).toBe(false)
  })

  it('未登录时不授予任何权限', () => {
    expect(can('ANALYSIS_VIEW')).toBe(false)
    expect(landingPath()).toBe('/login')
  })
})

describe('页面准入与登录落点', () => {
  it('三员落到系统管理', () => {
    for (const role of ['SYSTEM_ADMIN', 'SECURITY_ADMIN', 'AUDITOR']) {
      loginAs(role)
      expect(landingPath()).toBe('/system')
    }
  })

  it('业务角色落到驾驶舱', () => {
    for (const role of ['PROFESSIONAL_LEAD', 'TEACHER', 'DATA_ANALYST']) {
      loginAs(role)
      expect(landingPath()).toBe('/dashboard')
    }
  })

  it('firstAllowedPath 按路由顺序取第一个有权页面（系统管理员为 /ai）', () => {
    loginAs('SYSTEM_ADMIN')
    // 系统管理员无业务查看权，唯一能进的是 /ai；这也是它曾经「登录后落到 AI 页」的原因，
    // 现由 ROLE_HOME 显式覆盖为 /system（见上一条用例）。
    expect(firstAllowedPath()).toBe('/ai')
  })

  it('PAGE_ACCESS 的键都是绝对路径且都有准入权限', () => {
    for (const [path, perms] of Object.entries(PAGE_ACCESS)) {
      expect(path.startsWith('/')).toBe(true)
      expect(perms.length).toBeGreaterThan(0)
    }
  })

  it('每个角色的落点都在 PAGE_ACCESS 内且该角色确有权', () => {
    for (const [role, home] of Object.entries(ROLE_HOME)) {
      const need = PAGE_ACCESS[home]
      expect(need, `${role} 的落点 ${home} 未在 PAGE_ACCESS 登记`).toBeDefined()
      const perms = permsFor([role])
      expect(need.some(p => perms.includes(p)), `${role} 无权访问落点 ${home}`).toBe(true)
    }
  })
})
