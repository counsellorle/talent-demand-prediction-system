<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import {
  queryAuditLogs, exportAuditLogs, queryRoles, queryUsers, type AuditLog, type UserView
} from '@/api/system'
import { getAccessRoles } from '@/api/client'

/**
 * M6 / T-058 系统管理：审计日志（只读）、CSV 导出、角色与用户列表。
 * 角色由后端 JWT 令牌解析（前端不传 role，不可伪造）；
 * 按角色适配页签，避免三员分立下越权页签直接报错（AC-25/30/31）：
 * - 审计员：审计日志只读 + 导出；
 * - 系统管理员：用户 + 角色（不参与审计与业务审批，INV-06）；
 * - 安全管理员：仅角色（OPEN-02：管安全策略与权限，不维护账号）；
 * - 其他角色：显式提示无系统管理权限。
 */
const myRoles = getAccessRoles()
const isAuditor = computed(() => myRoles.includes('AUDITOR'))
const isSystemAdmin = computed(() => myRoles.includes('SYSTEM_ADMIN'))
const canManageRoles = computed(() => isSystemAdmin.value || myRoles.includes('SECURITY_ADMIN'))
const hasSystemAccess = computed(() => isAuditor.value || canManageRoles.value)

const activeTab = ref(isAuditor.value ? 'audit' : 'roles')

const logLoading = ref(false)
const logError = ref<string | null>(null)
const logs = ref<AuditLog[]>([])
const exporting = ref(false)
const exportError = ref<string | null>(null)

const roleLoading = ref(false)
const roleList = ref<string[]>([])
const userLoading = ref(false)
const userError = ref<string | null>(null)
const users = ref<UserView[]>([])

async function loadLogs() {
  logLoading.value = true
  logError.value = null
  try {
    logs.value = await queryAuditLogs()
  } catch (e) {
    logs.value = []
    logError.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    logLoading.value = false
  }
}

async function doExport() {
  exporting.value = true
  exportError.value = null
  try {
    const blob = await exportAuditLogs()
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `audit-${new Date().toISOString().slice(0, 10)}.csv`
    a.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    exportError.value = e instanceof Error ? e.message : '导出失败'
  } finally {
    exporting.value = false
  }
}

async function loadRoles() {
  roleLoading.value = true
  try { roleList.value = await queryRoles() } catch { roleList.value = [] } finally { roleLoading.value = false }
}

async function loadUsers() {
  userLoading.value = true
  userError.value = null
  try {
    users.value = await queryUsers()
  } catch (e) {
    users.value = []
    userError.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    userLoading.value = false
  }
}

function onTabChange(name: string) {
  if (name === 'roles' && roleList.value.length === 0) loadRoles()
  if (name === 'users') loadUsers()
}

onMounted(() => {
  // 只加载当前角色有权访问的数据，避免无谓的越权请求
  if (isAuditor.value) loadLogs()
  if (canManageRoles.value) loadRoles()
})
</script>

<template>
  <div class="system-page">
    <el-card>
      <template #header><span>系统管理</span></template>

      <!-- 无系统管理权限：显式说明职责边界，不展示空页签 -->
      <el-result v-if="!hasSystemAccess" icon="warning" title="当前角色无系统管理权限"
                 :sub-title="`当前角色：${myRoles.join('、') || '未知'}；审计日志仅审计员可读，用户与角色管理由系统管理员/安全管理员负责（三员分立）`" />

      <el-tabs v-else v-model="activeTab" @tab-change="onTabChange">
        <!-- 审计日志：仅审计员 -->
        <el-tab-pane v-if="isAuditor" label="审计日志" name="audit">
          <div class="tab-actions">
            <el-button type="primary" size="small" :loading="exporting" @click="doExport">导出 CSV</el-button>
            <el-button size="small" @click="loadLogs">刷新</el-button>
          </div>
          <el-alert v-if="exportError" :title="`导出失败：${exportError}`" type="error" show-icon :closable="false"
                    style="margin-bottom: 12px" />
          <el-skeleton v-if="logLoading" :rows="6" animated />
          <el-alert v-else-if="logError" :title="`加载失败：${logError}`" type="error" show-icon />
          <el-empty v-else-if="logs.length === 0" description="暂无审计日志" />
          <el-table v-else :data="logs" size="small" border>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="timestamp" label="时间" width="160" />
            <el-table-column prop="actor" label="操作人" width="120" />
            <el-table-column prop="operation" label="操作" width="140" />
            <el-table-column prop="detail" label="详情" />
            <el-table-column prop="result" label="结果" width="90" />
            <el-table-column prop="traceId" label="TraceId" width="180" />
          </el-table>
        </el-tab-pane>

        <!-- 角色：系统管理员 / 安全管理员 -->
        <el-tab-pane v-if="canManageRoles" label="角色管理" name="roles">
          <el-skeleton v-if="roleLoading" :rows="4" animated />
          <el-empty v-else-if="roleList.length === 0" description="暂无角色数据或无权访问" />
          <el-table v-else :data="roleList.map((r, i) => ({ code: r.split(':')[0], label: r.split(':')[1] || '', id: i }))"
                    size="small" border>
            <el-table-column prop="code" label="角色编码" />
            <el-table-column prop="label" label="角色名称" />
          </el-table>
        </el-tab-pane>

        <!-- 用户：仅系统管理员（安全管理员不维护账号，OPEN-02 / INV-06） -->
        <el-tab-pane v-if="isSystemAdmin" label="用户管理" name="users">
          <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px"
                    title="账号来源：AUTH_ACCOUNTS 环境变量（生产可切换统一认证）；列表仅展示脱敏信息，不返回口令或摘要" />
          <el-skeleton v-if="userLoading" :rows="4" animated />
          <el-alert v-else-if="userError" :title="`用户列表加载失败：${userError}`" type="error" show-icon />
          <el-empty v-else-if="users.length === 0" description="当前无可用账号配置（AUTH_ACCOUNTS 为空）" />
          <el-table v-else :data="users" size="small" border>
            <el-table-column prop="username" label="用户名" min-width="160" />
            <el-table-column prop="roleLabel" label="角色" min-width="140">
              <template #default="{ row }">
                {{ row.roleLabel || row.role || '未分配' }}
              </template>
            </el-table-column>
            <el-table-column prop="role" label="角色编码" min-width="150" />
            <el-table-column prop="status" label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
                  {{ row.status === 'ENABLED' ? '启用' : row.status }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<style scoped>
.system-page { padding: 8px; }
.tab-actions { display: flex; gap: 8px; margin-bottom: 12px; }
</style>
