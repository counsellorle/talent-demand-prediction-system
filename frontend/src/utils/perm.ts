import { getAccessRoles } from '@/api/client'

/**
 * 前端权限判定（P2）：与后端 RbacPolicy 保持同一份「角色 → 功能」映射。
 *
 * <p>原则：前端只做「隐藏/置灰」，真正拦截始终在后端
 * （EndpointAccessPolicy + 控制器 RBAC）。这里漏一项的后果是"按钮可见但点击返回 403"，
 * 不会造成越权；反过来多给一项也只是多显示一个按钮。</p>
 */

export type Permission =
  | 'ANALYSIS_VIEW'
  | 'PREDICTION_VIEW'
  | 'COURSE_UPDATE_SUBMIT'
  | 'COURSE_UPDATE_APPROVE'
  | 'BUSINESS_DATA_APPROVE'
  | 'ADJUSTMENT_CONFIRM'
  | 'REPORT_COMPILE'
  | 'REPORT_EXPORT'
  | 'RESOURCE_DOWNLOAD'
  | 'TAG_CORRECT'
  | 'COLLECTION_CONFIG'
  | 'QUALITY_MANAGE'
  | 'USER_MANAGE'
  | 'SYSTEM_CONFIG'
  | 'TASK_SCHEDULE'
  | 'BACKUP_RESTORE'
  | 'AI_CONFIG'
  | 'AI_USAGE_VIEW'
  | 'AUDIT_LOG_VIEW'
  | 'AUDIT_EXPORT'
  | 'PERMISSION_APPROVE'
  | 'SECURITY_POLICY_CONFIG'
  | 'AUDIT_POLICY_CONFIG'

const ROLE_PERMISSIONS: Record<string, Permission[]> = {
  SYSTEM_ADMIN: ['USER_MANAGE', 'SYSTEM_CONFIG', 'TASK_SCHEDULE', 'BACKUP_RESTORE', 'AI_CONFIG', 'AI_USAGE_VIEW'],
  SECURITY_ADMIN: ['PERMISSION_APPROVE', 'SECURITY_POLICY_CONFIG', 'AUDIT_POLICY_CONFIG', 'ANALYSIS_VIEW', 'PREDICTION_VIEW'],
  AUDITOR: ['AUDIT_LOG_VIEW', 'AUDIT_EXPORT'],
  PROFESSIONAL_LEAD: [
    'ANALYSIS_VIEW', 'PREDICTION_VIEW', 'COURSE_UPDATE_APPROVE',
    'ADJUSTMENT_CONFIRM', 'BUSINESS_DATA_APPROVE', 'RESOURCE_DOWNLOAD', 'REPORT_EXPORT'
  ],
  TEACHER: ['ANALYSIS_VIEW', 'PREDICTION_VIEW', 'RESOURCE_DOWNLOAD', 'COURSE_UPDATE_SUBMIT', 'REPORT_EXPORT'],
  DATA_ANALYST: [
    'COLLECTION_CONFIG', 'QUALITY_MANAGE', 'TAG_CORRECT', 'REPORT_COMPILE', 'REPORT_EXPORT',
    'ANALYSIS_VIEW', 'PREDICTION_VIEW', 'AI_USAGE_VIEW'
  ]
}

/** 角色集合 → 权限集合（供响应式场景使用：调用方把 roles 作为依赖，避免 computed 不重算）。 */
export function permsFor(roles: string[]): Permission[] {
  const out = new Set<Permission>()
  for (const role of roles) {
    for (const p of ROLE_PERMISSIONS[role] ?? []) out.add(p)
  }
  return Array.from(out)
}

/** 当前会话是否具备某功能权限（角色取自内存令牌，不落 localStorage）。 */
export function can(permission: Permission): boolean {
  return getAccessRoles().some(role => (ROLE_PERMISSIONS[role] ?? []).includes(permission))
}

/** 任一满足（页面级：一个页面可能有多条准入路径）。 */
export function canAny(permissions: Permission[]): boolean {
  return permissions.some(p => can(p))
}

/**
 * 导航可见性：一个页面允许多条准入路径。
 * 与后端 EndpointAccessPolicy 的查看类权限保持一致，避免"菜单点得进去、页面全 403"。
 */
export const PAGE_ACCESS: Record<string, Permission[]> = {
  '/dashboard': ['ANALYSIS_VIEW'],
  '/analysis': ['ANALYSIS_VIEW'],
  '/prediction': ['PREDICTION_VIEW'],
  '/adjustment': ['ANALYSIS_VIEW'],
  '/curriculum': ['ANALYSIS_VIEW'],
  '/collection': ['ANALYSIS_VIEW'],
  '/report': ['ANALYSIS_VIEW', 'REPORT_COMPILE'],
  '/ai': ['AI_USAGE_VIEW', 'AI_CONFIG'],
  '/system': ['USER_MANAGE', 'PERMISSION_APPROVE', 'AUDIT_LOG_VIEW']
}

/** 该账号第一个可访问的页面（用于登录后/越权跳转的落点）。 */
export function firstAllowedPath(): string {
  const order = ['/dashboard', '/analysis', '/adjustment', '/curriculum', '/collection', '/report', '/ai', '/system']
  for (const path of order) {
    if (canAny(PAGE_ACCESS[path] ?? [])) return path
  }
  return '/login'
}

/**
 * 各角色的默认落点（登录后、访问无权页面时的落点）。
 *
 * <p>为什么不直接用 firstAllowedPath：它按路由声明顺序取第一个有权的页面，
 * 结果系统管理员登录后落到 /ai（AI 大模型），审计员落到 /system——都不是本角色的主战场。
 * 这里显式声明"这个角色进来应该先看哪"，只有默认落点无权时才回退到 firstAllowedPath。</p>
 */
export const ROLE_HOME: Record<string, string> = {
  SYSTEM_ADMIN: '/system',
  SECURITY_ADMIN: '/system',
  AUDITOR: '/system',
  PROFESSIONAL_LEAD: '/dashboard',
  TEACHER: '/dashboard',
  DATA_ANALYST: '/dashboard'
}

/** 按角色取默认落点；账号多角色时取第一个「落点页面确实有权」的角色。 */
export function landingPath(): string {
  const roles = getAccessRoles()
  const mine = permsFor(roles)
  for (const role of roles) {
    const home = ROLE_HOME[role]
    if (!home) continue
    const need = PAGE_ACCESS[home] ?? []
    if (need.length === 0 || need.some(p => mine.includes(p))) return home
  }
  return firstAllowedPath()
}
