import { createRouter, createWebHistory, RouteRecordRaw } from 'vue-router'
import { getAccessToken } from '@/api/client'

/** 页面路由骨架，对应 spec.md SCN 与 tasks.md 各业务域 */
const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/dashboard' },
  { path: '/login', name: 'login', component: () => import('@/views/login/Index.vue'), meta: { title: '登录', public: true } },
  { path: '/dashboard', name: 'dashboard', component: () => import('@/views/dashboard/Index.vue'), meta: { title: '工作台' } },
  { path: '/collection', name: 'collection', component: () => import('@/views/collection/Index.vue'), meta: { title: '数据采集' } },
  { path: '/analysis', name: 'analysis', component: () => import('@/views/analysis/Index.vue'), meta: { title: '多维分析' } },
  { path: '/prediction', name: 'prediction', component: () => import('@/views/prediction/Index.vue'), meta: { title: '预测看板' } },
  { path: '/curriculum', name: 'curriculum', component: () => import('@/views/curriculum/Index.vue'), meta: { title: '课程体系' } },
  { path: '/report', name: 'report', component: () => import('@/views/report/Index.vue'), meta: { title: '报告中心' } },
  { path: '/system', name: 'system', component: () => import('@/views/system/Index.vue'), meta: { title: '系统管理' } }
]

export const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * M6 / ADR-04：访问令牌仅存内存，受保护页面须先登录。
 * 未登录访问业务页跳 /login，登录后回跳原目标；meta.public 页面（登录页）直接放行。
 * 注意：刷新页面内存令牌丢失会跳回登录页，这是"令牌不落 localStorage"的既定权衡。
 */
router.beforeEach((to) => {
  if (to.meta.public) {
    // 已登录再访问登录页，直接进系统，避免重复登录
    return getAccessToken() ? { path: '/dashboard' } : true
  }
  if (!getAccessToken()) {
    return { path: '/login', query: to.fullPath === '/' ? undefined : { redirect: to.fullPath } }
  }
  return true
})

export default router
