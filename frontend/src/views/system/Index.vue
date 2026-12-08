<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { ElMessageBox } from 'element-plus/es/components/message-box/index.mjs'
import {
  queryAuditLogs, exportAuditLogs, queryRoles, queryAccounts, createAccount, updateAccount, deleteAccount,
  type AuditLog, type AccountRecord
} from '@/api/system'
import { getAccessRoles, getAuthUsername } from '@/api/client'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import AppIcon from '@/components/AppIcon.vue'

/**
 * 系统管理（原型 8）。
 * 三员分立：审计员只看审计日志、系统管理员维护账号、安全管理员配置角色权限，
 * 页签按当前令牌角色渲染，但真正的越权拦截在后端（前端不冒充鉴权）。
 */
const myRoles = getAccessRoles()
const isAuditor = computed(() => myRoles.includes('AUDITOR'))
const isSystemAdmin = computed(() => myRoles.includes('SYSTEM_ADMIN'))
const canManageRoles = computed(() => isSystemAdmin.value || myRoles.includes('SECURITY_ADMIN'))
const hasSystemAccess = computed(() => isAuditor.value || canManageRoles.value)
// 三员分立：审计日志仅审计员可读，系统管理员查看会得到 E403，因此不在前端发起该请求
const canReadAudit = computed(() => isAuditor.value)

const ROLE_META: Record<string, { label: string; duty: string }> = {
  SYSTEM_ADMIN: { label: '系统管理员', duty: '账号与系统配置维护，不参与审计与业务审批（三员分立）' },
  SECURITY_ADMIN: { label: '安全管理员', duty: '安全策略与角色权限配置，不维护业务数据' },
  AUDITOR: { label: '审计员', duty: '审计日志只读与导出，不修改任何业务数据' },
  PROFESSIONAL_LEAD: { label: '专业负责人', duty: '课程体系维护、课程更新审批、调整建议确认' },
  TEACHER: { label: '教师', duty: '课程资源浏览、提交课程更新建议' },
  DATA_ANALYST: { label: '数据分析员', duty: '数据采集执行、需求分析与预测、报告生成' }
}

const activeTab = ref(isAuditor.value ? 'audit' : isSystemAdmin.value ? 'users' : canManageRoles.value ? 'roles' : 'info')
const logs = ref<AuditLog[]>([])
const users = ref<AccountRecord[]>([])
const roleList = ref<string[]>([])
const loading = ref(false)
const error = ref<string | null>(null)
const exporting = ref(false)

const roleCount = computed(() => new Set(users.value.map(u => u.role).filter(Boolean)).size || roleList.value.length)
// 后端返回状态为 ENABLED（配置化凭证目录），兼容 ACTIVE 写法
const isEnabled = (status: string | null | undefined): boolean => status === 'ENABLED' || status === 'ACTIVE'
const activeCount = computed(() => users.value.filter(u => isEnabled(u.status)).length)

function roleLabel(code: string | null): string {
  return code ? (ROLE_META[code]?.label ?? code) : '—'
}

async function loadLogs(): Promise<void> {
  try {
    logs.value = await queryAuditLogs()
  } catch (e) {
    logs.value = []
    error.value = e instanceof Error ? e.message : '审计日志加载失败'
  }
}

async function loadUsers(): Promise<void> {
  try {
    users.value = await queryAccounts()
  } catch (e) {
    users.value = []
    error.value = e instanceof Error ? e.message : '账号列表加载失败'
  }
}

/* ---------------- 账号维护（M9）：新增 / 改角色 / 重置口令 / 启停 / 删除 ---------------- */
const accountVisible = ref(false)
const accountSaving = ref(false)
const editingAccount = ref<AccountRecord | null>(null)
const accountForm = ref({
  username: '',
  password: '',
  role: 'TEACHER',
  status: 'ENABLED',
  remark: ''
})

const ROLE_OPTIONS = Object.entries(ROLE_META).map(([value, meta]) => ({ value, label: meta.label }))

function openCreateAccount(): void {
  editingAccount.value = null
  accountForm.value = { username: '', password: '', role: 'TEACHER', status: 'ENABLED', remark: '' }
  accountVisible.value = true
}

function openEditAccount(row: AccountRecord): void {
  editingAccount.value = row
  accountForm.value = {
    username: row.username,
    password: '',
    role: row.role,
    status: row.status,
    remark: row.remark ?? ''
  }
  accountVisible.value = true
}

async function saveAccount(): Promise<void> {
  const f = accountForm.value
  if (!editingAccount.value) {
    if (!f.username.trim()) { ElMessage.warning('请填写账号'); return }
    if (f.password.length < 8) { ElMessage.warning('口令至少 8 位，且需包含字母与数字'); return }
  }
  if (f.password && f.password.length < 8) {
    ElMessage.warning('口令至少 8 位，且需包含字母与数字')
    return
  }
  accountSaving.value = true
  try {
    if (editingAccount.value) {
      await updateAccount(editingAccount.value.id, {
        role: f.role,
        status: f.status,
        remark: f.remark,
        ...(f.password ? { password: f.password } : {})
      })
      ElMessage.success('账号已更新')
    } else {
      await createAccount({
        username: f.username.trim(),
        password: f.password,
        role: f.role,
        remark: f.remark
      })
      ElMessage.success('账号已创建，可用新口令登录')
    }
    accountVisible.value = false
    await loadUsers()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    accountSaving.value = false
  }
}

async function removeAccount(row: AccountRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除账号「${row.username}」？删除后该账号立即无法登录，操作不可恢复。`,
      '删除账号', { type: 'warning', confirmButtonText: '删除' })
  } catch {
    return
  }
  try {
    await deleteAccount(row.id)
    ElMessage.success('账号已删除')
    await loadUsers()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败')
  }
}

async function toggleStatus(row: AccountRecord): Promise<void> {
  const next = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  try {
    await updateAccount(row.id, { status: next })
    ElMessage.success(next === 'ENABLED' ? '已启用' : '已停用')
    await loadUsers()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '状态修改失败')
  }
}

async function loadRoles(): Promise<void> {
  try {
    roleList.value = await queryRoles()
  } catch {
    roleList.value = []
  }
}

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    await Promise.all([
      canReadAudit.value ? loadLogs() : Promise.resolve(),
      isSystemAdmin.value ? loadUsers() : Promise.resolve(),
      canManageRoles.value ? loadRoles() : Promise.resolve()
    ])
  } finally {
    loading.value = false
  }
}

function onTabChange(name: string): void {
  if (name === 'users' && isSystemAdmin.value && !users.value.length) loadUsers()
  if (name === 'roles' && !roleList.value.length) loadRoles()
  if (name === 'audit' && canReadAudit.value && !logs.value.length) loadLogs()
}

async function doExport(): Promise<void> {
  exporting.value = true
  try {
    const blob = await exportAuditLogs()
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `audit-${new Date().toISOString().slice(0, 10)}.csv`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('审计日志已导出')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader title="系统管理"
                subtitle="账号、角色权限与审计轨迹；三员分立互不越权，敏感操作留痕可追溯">
      <template #actions>
        <el-button :loading="loading" @click="load">
          <AppIcon name="refresh" :size="14" style="margin-right: 4px" />刷新
        </el-button>
        <el-button v-if="isSystemAdmin" type="primary" @click="openCreateAccount">
          <AppIcon name="plus" :size="14" style="margin-right: 4px" />新增账号
        </el-button>
        <el-button v-if="canReadAudit" :loading="exporting" @click="doExport">
          <AppIcon name="download" :size="14" style="margin-right: 4px" />导出审计日志
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="alert" />
    <el-empty v-if="!hasSystemAccess" description="当前账号无系统管理权限（需系统管理员 / 安全管理员 / 审计员）"
              class="empty" />

    <template v-else>
      <div class="kpi-grid">
        <StatCard label="系统账号" :value="users.length || null" unit="个" icon="users" tone="blue" :loading="loading"
                  :note="users.length ? `启用 ${activeCount} 个` : '当前角色不可见账号列表'" />
        <StatCard label="角色数量" :value="roleCount || null" unit="类" icon="shield" tone="violet" :loading="loading"
                  note="三员分立 + 业务角色" />
        <StatCard label="审计记录" :value="canReadAudit ? logs.length : null" unit="条" icon="report" tone="green"
                  :loading="loading"
                  :note="canReadAudit ? '只写不改不删' : '仅审计员可读（三员分立）'" />
        <StatCard label="当前账号" :value="getAuthUsername() ?? '—'" icon="target" tone="orange"
                  :note="myRoles.map(r => ROLE_META[r]?.label ?? r).join(' / ') || '未解析到角色'" />
      </div>

      <SectionCard class="row" :padded="false" title="账号与权限"
                   subtitle="账号来源于环境变量凭证目录，口令摘要入库前已哈希，明文不落库">
        <el-tabs v-model="activeTab" class="tabs" @tab-change="onTabChange">
          <el-tab-pane v-if="isSystemAdmin" label="账号列表" name="users">
            <div class="pane">
              <el-table :data="users" size="small" v-loading="loading">
                <el-table-column prop="username" label="账号" min-width="160" />
                <el-table-column label="角色" min-width="160">
                  <template #default="{ row }">{{ row.roleLabel || roleLabel(row.role) }}</template>
                </el-table-column>
                <el-table-column label="角色编码" width="190">
                  <template #default="{ row }"><span class="mono muted">{{ row.role ?? '—' }}</span></template>
                </el-table-column>
                <el-table-column label="状态" width="96">
                  <template #default="{ row }">
                    <el-tag size="small" :type="isEnabled(row.status) ? 'success' : 'info'" effect="plain">
                      {{ isEnabled(row.status) ? '启用' : '停用' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="来源" width="76">
                  <template #default="{ row }">
                    <span class="muted">{{ row.source === 'ENV' ? '环境变量' : '页面创建' }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="最近登录" width="150">
                  <template #default="{ row }">
                    <span class="muted">{{ row.lastLoginAt ?? '—' }}</span>
                  </template>
                </el-table-column>
                <el-table-column v-if="isSystemAdmin" label="操作" width="150" fixed="right">
                  <template #default="{ row }">
                    <el-button link type="primary" size="small" @click="openEditAccount(row)">编辑</el-button>
                    <el-button link size="small" @click="toggleStatus(row)">
                      {{ isEnabled(row.status) ? '停用' : '启用' }}
                    </el-button>
                    <el-button link type="danger" size="small" @click="removeAccount(row)">删除</el-button>
                  </template>
                </el-table-column>
                <template #empty>
                  <el-empty :description="isSystemAdmin ? '暂无账号数据' : '当前角色无账号查看权限（INV-06）'" :image-size="60" />
                </template>
              </el-table>
            </div>
          </el-tab-pane>

          <el-tab-pane v-if="canManageRoles" label="角色权限" name="roles">
            <div class="pane">
              <div class="role-grid">
                <div v-for="r in (roleList.length ? roleList : Object.keys(ROLE_META))" :key="r" class="role-card">
                  <div class="role-head">
                    <AppIcon name="shield" :size="15" />
                    <span class="role-name">{{ ROLE_META[r]?.label ?? r }}</span>
                  </div>
                  <div class="role-code mono">{{ r }}</div>
                  <p class="role-duty">{{ ROLE_META[r]?.duty ?? '角色职责未定义' }}</p>
                </div>
              </div>
              <p class="note">权限矩阵由后端 RBAC 策略强制校验，前端仅按令牌角色渲染可见范围，不能通过前端参数提权。</p>
            </div>
          </el-tab-pane>

          <el-tab-pane v-if="canReadAudit" label="审计日志" name="audit">
            <div class="pane">
              <el-table :data="logs" size="small" v-loading="loading" max-height="420">
                <el-table-column prop="timestamp" label="时间" width="170" />
                <el-table-column prop="actor" label="操作人" width="130" />
                <el-table-column prop="operation" label="操作" width="170" />
                <el-table-column prop="detail" label="详情" min-width="260" show-overflow-tooltip />
                <el-table-column label="结果" width="90">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.result === 'success' ? 'success' : 'danger'" effect="plain">
                      {{ row.result === 'success' ? '成功' : '失败' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="链路 ID" width="180">
                  <template #default="{ row }"><span class="mono muted">{{ row.traceId }}</span></template>
                </el-table-column>
                <template #empty><el-empty description="暂无审计记录" :image-size="60" /></template>
              </el-table>
            </div>
          </el-tab-pane>

          <el-tab-pane label="系统信息" name="info">
            <div class="pane">
              <el-descriptions :column="2" border size="small">
                <el-descriptions-item label="系统版本">v1.0.0（产业数据库与人才需求预测系统）</el-descriptions-item>
                <el-descriptions-item label="权限模型">RBAC · 三员分立（系统 / 安全 / 审计）</el-descriptions-item>
                <el-descriptions-item label="认证方式">JWT 访问令牌 + 刷新令牌，令牌仅存内存</el-descriptions-item>
                <el-descriptions-item label="数据存储">MySQL 8（Flyway 版本化迁移）</el-descriptions-item>
                <el-descriptions-item label="数据合规">仅接入合法公开数据集与公开统计，robots 不允许即拒绝</el-descriptions-item>
                <el-descriptions-item label="审计策略">登录、采集、确认、生成等关键操作全部留痕，只写不改</el-descriptions-item>
              </el-descriptions>
            </div>
          </el-tab-pane>
        </el-tabs>
      </SectionCard>
    </template>

    <el-dialog v-model="accountVisible" :title="editingAccount ? '编辑账号' : '新增账号'" width="520px">
      <el-form label-width="88px">
        <el-form-item label="账号" required>
          <el-input v-model="accountForm.username" :disabled="!!editingAccount"
                    placeholder="3~32 位，字母开头，可含数字/下划线/中划线" />
        </el-form-item>
        <el-form-item :label="editingAccount ? '重置口令' : '口令'" :required="!editingAccount">
          <el-input v-model="accountForm.password" type="password" show-password
                    :placeholder="editingAccount ? '留空表示不修改口令' : '至少 8 位，含字母与数字'" />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="accountForm.role" style="width: 100%">
            <el-option v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value" :label="r.label" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="editingAccount" label="状态">
          <el-radio-group v-model="accountForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="accountForm.remark" type="textarea" :rows="2" placeholder="用途说明，如：2027 级课程维护" />
        </el-form-item>
      </el-form>
      <p class="dialog-note">
        三员分立：不能删除自己、不能停用或降级最后一个系统管理员；所有账号变更都会写审计日志。
      </p>
      <template #footer>
        <el-button @click="accountVisible = false">取消</el-button>
        <el-button type="primary" :loading="accountSaving" @click="saveAccount">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.muted { color: var(--text-3); font-size: 11.5px; }
.dialog-note { margin: 4px 0 0; font-size: 11px; color: var(--text-3); line-height: 1.7; }
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.empty { background: #fff; border: 1px solid var(--border); border-radius: var(--radius); padding: 60px 0; }
.row { margin-top: 14px; }
.tabs { padding: 0 16px; }
.tabs :deep(.el-tabs__header) { margin-bottom: 14px; }
.pane { padding-bottom: 16px; }

.role-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 12px; }
.role-card { border: 1px solid var(--border); border-radius: 9px; padding: 12px 13px; background: #fcfdff; }
.role-head { display: flex; align-items: center; gap: 6px; color: var(--brand); }
.role-name { font-size: 13px; font-weight: 600; color: var(--text); }
.role-code { font-size: 10.5px; color: var(--text-3); margin: 5px 0 7px; }
.role-duty { font-size: 11.5px; color: var(--text-3); line-height: 1.7; margin: 0; }
.note { font-size: 11px; color: var(--text-3); margin: 12px 0 0; line-height: 1.7; }
</style>
