import { createRouter, createWebHistory, RouteRecordRaw } from 'vue-router'
import { getAccessToken } from '@/api/client'
import { canAny, firstAllowedPath, PAGE_ACCESS, Permission } from '@/utils/perm'

/** 导航准入：把页面 → 权限映射写进 meta，菜单与路由守卫共用同一份（P2）。 */
const access = (path: string) => ({ perm: (PAGE_ACCESS[path] ?? []) as Permission[] })

/** 页面路由骨架，与原型 7 个模块一一对应；预测页作为分析页的深入入口保留，不占导航。 */
const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/dashboard' },
  { path: '/login', name: 'login', component: () => import('@/views/login/Index.vue'), meta: { title: '登录', public: true } },
  { path: '/dashboard', name: 'dashboard', component: () => import('@/views/dashboard/Index.vue'), meta: { title: '产业数据库概览', ...access('/dashboard') } },
  { path: '/analysis', name: 'analysis', component: () => import('@/views/analysis/Index.vue'), meta: { title: '岗位需求与技能分析', ...access('/analysis') } },
  { path: '/adjustment', name: 'adjustment', component: () => import('@/views/adjustment/Index.vue'), meta: { title: '专业调整建议', ...access('/adjustment') } },
  { path: '/curriculum', name: 'curriculum', component: () => import('@/views/curriculum/Index.vue'), meta: { title: '课程体系与知识点', ...access('/curriculum') } },
  { path: '/collection', name: 'collection', component: () => import('@/views/collection/Index.vue'), meta: { title: '数据导入与分析', ...access('/collection') } },
  { path: '/ai', name: 'ai', component: () => import('@/views/ai/Index.vue'), meta: { title: 'AI 大模型', ...access('/ai') } },
  { path: '/report', name: 'report', component: () => import('@/views/report/Index.vue'), meta: { title: '报告与成果', ...access('/report') } },
  { path: '/system', name: 'system', component: () => import('@/views/system/Index.vue'), meta: { title: '系统管理', ...access('/system') } },
  /* 预测看板：能力保留，从"岗位需求与技能分析"进入 */
  { path: '/prediction', name: 'prediction', component: () => import('@/views/prediction/Index.vue'), meta: { title: '需求预测', ...access('/prediction') } }
]

export const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * M6 / ADR-04：访问令牌仅存内存，受保护页面须先登录。
 * 未登录访问业务页跳 /login，登录后回跳原目标；meta.public 页面（登录页）直接放行。
 * 注意：刷新页面内存令牌丢失会跳回登录页，这是"令牌不落 localStorage"的既定权衡。
 *
 * P2：再加一道「页面准入」——角色无该页任何准入权限时跳到它第一个可访问的页面，
 * 避免系统管理员/审计员登录后直接落在满屏 403 的概览页。前端只是体验层，后端仍会拦。
 */
router.beforeEach((to) => {
  if (to.meta.public) {
    return getAccessToken() ? { path: firstAllowedPath() } : true
  }
  if (!getAccessToken()) {
    return { path: '/login', query: to.fullPath === '/' ? undefined : { redirect: to.fullPath } }
  }
  const perm = to.meta.perm as Permission[] | undefined
  if (perm && perm.length && !canAny(perm)) {
    const fallback = firstAllowedPath()
    if (fallback !== to.path && fallback !== '/login') {
      return { path: fallback, query: { denied: to.fullPath } }
    }
  }
  return true
})

export default router
