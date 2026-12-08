<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus/es/components/message-box/index.mjs'
import { logout } from '@/api/auth'
import { getAccessRoles, getAuthUsername } from '@/api/client'
import { canAny, permsFor, PAGE_ACCESS, Permission } from '@/utils/perm'
import AppIcon from '@/components/AppIcon.vue'

/**
 * 应用壳层（对齐原型）：左侧深蓝导航（分组 + 品牌 + 状态页脚），
 * 顶部面包屑 + 全局搜索 + 账号菜单，右侧内容区。
 * 令牌仍只存内存（ADR-04），账号信息从内存中的 JWT 解析，不落 localStorage。
 */
const route = useRoute()
const router = useRouter()

const NAV = [
  {
    group: '长三角区域人才研究',
    items: [
      { path: '/dashboard', label: '产业数据库概览', icon: 'overview' },
      { path: '/analysis', label: '岗位需求与技能分析', icon: 'analysis' },
      { path: '/adjustment', label: '专业调整建议', icon: 'adjust' }
    ]
  },
  {
    group: '智能应用',
    items: [
      { path: '/curriculum', label: '课程体系与知识点', icon: 'book' },
      { path: '/collection', label: '数据导入与分析', icon: 'import' },
      { path: '/ai', label: 'AI 大模型', icon: 'spark' },
      { path: '/report', label: '报告与成果', icon: 'report' },
      { path: '/system', label: '系统管理', icon: 'system' }
    ]
  }
]

const ROLE_LABELS: Record<string, string> = {
  SYSTEM_ADMIN: '系统管理员',
  SECURITY_ADMIN: '安全管理员',
  AUDITOR: '审计员',
  PROFESSIONAL_LEAD: '专业负责人',
  TEACHER: '教师',
  DATA_ANALYST: '数据分析员'
}

const isPublicPage = computed(() => route.meta.public === true)

/**
 * 导航按角色过滤（P2）：无该页任何准入权限的菜单项不显示，
 * 与路由守卫、后端 EndpointAccessPolicy 共用 PAGE_ACCESS 一份映射。
 * roleList 在路由变化时刷新，这里随之重算。
 */
const visibleNav = computed(() => {
  const mine = permsFor(roleList.value)   // 显式依赖 roleList，登录/切换账号后重算
  return NAV
    .map(group => ({
      ...group,
      items: group.items.filter(item => {
        const perm = PAGE_ACCESS[item.path] as Permission[] | undefined
        return !perm || perm.length === 0 || perm.some(p => mine.includes(p))
      })
    }))
    .filter(group => group.items.length > 0)
})
const activePath = computed(() => (route.path === '/prediction' ? '/analysis' : route.path))
const current = computed(() => {
  for (const nav of NAV) {
    const hit = nav.items.find(i => i.path === activePath.value)
    if (hit) return { group: nav.group, item: hit }
  }
  return null
})
/** 账号与角色来自内存令牌，非响应式变量：路由变化时主动刷新，避免登录后仍显示"未登录"。 */
const username = ref('—')
const roleList = ref<string[]>([])
const roleLabel = computed(() =>
  roleList.value.length ? roleList.value.map(r => ROLE_LABELS[r] ?? r).join(' / ') : '—')

function syncIdentity(): void {
  username.value = getAuthUsername() ?? '当前账号'
  roleList.value = getAccessRoles()
}

watch(() => route.fullPath, syncIdentity)
onMounted(syncIdentity)

const keyword = ref('')
const helpVisible = ref(false)
const noticeVisible = ref(false)

function search(): void {
  const v = keyword.value.trim()
  router.push({ path: '/analysis', query: v ? { keyword: v } : undefined })
}

async function onLogout(): Promise<void> {
  try {
    await ElMessageBox.confirm('确认退出当前账号？', '退出登录', { type: 'warning', confirmButtonText: '退出' })
  } catch {
    return
  }
  await logout()
  await router.push('/login')
}
</script>

<template>
  <router-view v-if="isPublicPage" />

  <div v-else class="shell">
    <aside class="aside">
      <div class="brand">
        <div class="brand-mark">IT</div>
        <div class="brand-text">
          <div class="brand-name">产业人才智脑</div>
          <div class="brand-en">INDUSTRY TALENT INTELLIGENCE</div>
        </div>
      </div>

      <nav class="nav">
        <div v-for="group in visibleNav" :key="group.group" class="nav-group">
          <div class="nav-group-label">{{ group.group }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ active: activePath === item.path }"
            :title="item.label"
          >
            <AppIcon :name="item.icon" :size="17" />
            <span>{{ item.label }}</span>
          </router-link>
        </div>
      </nav>

      <div class="aside-foot">
        <div class="status-line"><i class="dot" />数据服务在线</div>
        <div class="status-sub">版本 v1.0.0 · 三员分立 RBAC</div>
        <div class="status-sub">数据来源：合法公开数据集</div>
      </div>
    </aside>

    <div class="main">
      <header class="header">
        <div class="crumb">
          <template v-if="current">
            <span class="crumb-group">{{ current.group }}</span>
            <span class="crumb-sep">/</span>
            <span class="crumb-current">{{ current.item.label }}</span>
          </template>
        </div>

        <div class="header-right">
          <el-input
            v-model="keyword"
            class="search"
            size="small"
            placeholder="搜索岗位 / 技能 / 企业"
            clearable
            @keyup.enter="search"
            @clear="search"
          >
            <template #prefix><AppIcon name="search" :size="14" /></template>
          </el-input>

          <el-popover v-model:visible="noticeVisible" placement="bottom-end" :width="260" trigger="click">
            <template #reference>
              <button class="icon-btn" type="button" aria-label="通知"><AppIcon name="bell" :size="16" /></button>
            </template>
            <div class="pop-title">系统通知</div>
            <p class="pop-text">暂无未读通知。采集批次异常、报告生成失败等事件会在此提示。</p>
          </el-popover>

          <button class="icon-btn" type="button" aria-label="帮助" @click="helpVisible = true">
            <AppIcon name="help" :size="16" />
          </button>

          <el-dropdown trigger="click">
            <div class="account">
              <span class="avatar">{{ username.slice(0, 1).toUpperCase() }}</span>
              <div class="account-text">
                <span class="account-name">{{ username }}</span>
                <span class="account-role">{{ roleLabel }}</span>
              </div>
              <AppIcon name="down" :size="12" />
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>账号：{{ username }}</el-dropdown-item>
                <el-dropdown-item disabled>角色：{{ roleLabel }}</el-dropdown-item>
                <el-dropdown-item divided @click="onLogout">
                  <AppIcon name="logout" :size="14" style="margin-right: 6px" />退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="content">
        <router-view v-slot="{ Component }">
          <transition name="page" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>

    <el-dialog v-model="helpVisible" title="使用说明" width="520px">
      <div class="help">
        <p><b>数据链路</b>：数据导入与分析 → 岗位需求与技能分析 → 专业调整建议 → 课程体系与知识点 → 报告与成果。</p>
        <p><b>数值口径</b>：页面上的总量、分布、薪资分位均由数据库聚合直接得出，不使用前端估算；无数据时显示空态并说明原因。</p>
        <p><b>安全约束</b>：访问令牌仅存内存，刷新页面需重新登录；三员分立（系统管理员 / 安全管理员 / 审计员）互不越权。</p>
        <p><b>数据合规</b>：仅接入合法公开数据源（公开数据集、公开统计、站点 robots 允许的公开页面）。</p>
      </div>
      <template #footer><el-button type="primary" @click="helpVisible = false">知道了</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.shell { display: flex; height: 100vh; overflow: hidden; }

/* ---------------- 侧栏 ---------------- */
.aside {
  width: 218px; flex-shrink: 0; display: flex; flex-direction: column;
  background: linear-gradient(180deg, var(--navy-800) 0%, var(--navy-900) 100%);
  color: #c7d5e8;
}
.brand { display: flex; align-items: center; gap: 10px; padding: 18px 18px 16px; }
.brand-mark {
  width: 30px; height: 30px; border-radius: 8px; flex-shrink: 0;
  background: linear-gradient(140deg, #3b82f6, #1e40af);
  color: #fff; font-size: 12px; font-weight: 700; letter-spacing: 0.5px;
  display: inline-flex; align-items: center; justify-content: center;
}
.brand-name { font-size: 14px; font-weight: 600; color: #fff; letter-spacing: 0.4px; }
.brand-en { font-size: 8px; letter-spacing: 0.7px; color: #6f8cb2; margin-top: 2px; }

.nav { flex: 1; overflow-y: auto; padding: 4px 10px 10px; }
.nav-group { margin-bottom: 14px; }
.nav-group-label { font-size: 10.5px; letter-spacing: 0.5px; color: #5f7ba1; padding: 8px 10px 6px; }
.nav-item {
  display: flex; align-items: center; gap: 9px;
  padding: 9px 10px; border-radius: 7px; margin-bottom: 2px;
  color: #b9c9dd; font-size: 13px; transition: background 0.15s, color 0.15s;
  position: relative;
}
.nav-item:hover { background: rgba(255, 255, 255, 0.06); color: #e6eefb; }
.nav-item.active { background: var(--navy-item); color: #fff; font-weight: 500; }
.nav-item.active::before {
  content: ''; position: absolute; left: 0; top: 9px; bottom: 9px; width: 3px;
  border-radius: 0 3px 3px 0; background: #4f8dfd;
}
.aside-foot { padding: 14px 18px 16px; border-top: 1px solid rgba(255, 255, 255, 0.07); }
.status-line { display: flex; align-items: center; gap: 6px; font-size: 11.5px; color: #9fb6d2; }
.dot { width: 6px; height: 6px; border-radius: 50%; background: #22c55e; box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.15); }
.status-sub { font-size: 10.5px; color: #5f7ba1; margin-top: 5px; line-height: 1.5; }

/* ---------------- 主区 ---------------- */
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.header {
  height: 54px; flex-shrink: 0; background: #fff; border-bottom: 1px solid var(--border);
  display: flex; align-items: center; justify-content: space-between; padding: 0 22px; gap: 16px;
}
.crumb { display: flex; align-items: center; gap: 7px; font-size: 12.5px; min-width: 0; }
.crumb-group { color: var(--text-3); white-space: nowrap; }
.crumb-sep { color: #c8d3e2; }
.crumb-current { color: var(--text); font-weight: 500; white-space: nowrap; }

.header-right { display: flex; align-items: center; gap: 10px; }
.search { width: 210px; }
.search :deep(.el-input__wrapper) { background: #f7f9fc; box-shadow: none; border: 1px solid var(--border); }
.icon-btn {
  width: 30px; height: 30px; border-radius: 7px; border: 1px solid transparent;
  background: transparent; color: var(--text-2); cursor: pointer;
  display: inline-flex; align-items: center; justify-content: center;
}
.icon-btn:hover { background: #f4f7fc; color: var(--brand); }
.account { display: flex; align-items: center; gap: 8px; cursor: pointer; padding: 3px 6px; border-radius: 8px; }
.account:hover { background: #f4f7fc; }
.avatar {
  width: 27px; height: 27px; border-radius: 50%; background: var(--brand-050); color: var(--brand);
  font-size: 12px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center;
}
.account-text { display: flex; flex-direction: column; line-height: 1.25; }
.account-name { font-size: 12.5px; color: var(--text); }
.account-role { font-size: 10.5px; color: var(--text-3); }

.content { flex: 1; overflow-y: auto; padding: 18px 22px 26px; }

.pop-title { font-size: 13px; font-weight: 600; margin-bottom: 6px; }
.pop-text { font-size: 12.5px; color: var(--text-3); margin: 0; line-height: 1.6; }
.help p { font-size: 13px; color: var(--text-2); line-height: 1.8; margin: 0 0 8px; }
.help b { color: var(--text); }

/* ---------------- 路由切换过渡 ----------------
   只做轻微上移淡入，不改变布局高度，避免内容区滚动位置跳动。 */
.page-enter-active, .page-leave-active { transition: opacity 0.16s ease, transform 0.16s ease; }
.page-enter-from { opacity: 0; transform: translateY(4px); }
.page-leave-to { opacity: 0; }

/* ---------------- 响应式 ----------------
   1180px 以下：侧栏收为 64px 图标栏，把宽度让给数据区（表格与图表更需要横向空间）。
   900px 以下：隐藏顶部搜索框与角色副标题，收紧页头与内容留白。 */
@media (max-width: 1180px) {
  .aside { width: 64px; }
  .brand { justify-content: center; padding: 16px 8px 14px; }
  .brand-text, .nav-group-label, .aside-foot { display: none; }
  .nav { padding: 4px 8px 10px; }
  .nav-group { margin-bottom: 10px; }
  .nav-item { justify-content: center; padding: 10px 8px; }
  .nav-item span { display: none; }
  .nav-item.active::before { top: 10px; bottom: 10px; }
  .content { padding: 16px 16px 22px; }
}

@media (max-width: 900px) {
  .search { display: none; }
  .crumb-group, .crumb-sep { display: none; }
  .account-role { display: none; }
  .header { padding: 0 14px; gap: 10px; height: 52px; }
  .content { padding: 14px 13px 20px; }
}

@media (max-width: 640px) {
  .header-right { gap: 4px; }
  .account-text { display: none; }
  .content { padding: 12px 10px 18px; }
}
</style>
