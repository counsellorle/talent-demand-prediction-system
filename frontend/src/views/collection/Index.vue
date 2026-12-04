<script setup lang="ts">
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  listCollectionTasks, createCollectionTask, runCollectionTask, getAsyncTask,
  listCollectionRuns, getCollectionSummary,
  type CollectionTask, type CreateCollectionTaskPayload,
  type CollectionRun, type CollectionSummary
} from '@/api/collection'

/**
 * M1/M7 数据采集：任务配置 + 异步真实执行 + 入库概览。
 * - 数据源支持 Excel/CSV 数据集（离线合法数据）与 HTTP JSON（后端白名单 + robots 检查）；
 * - 执行改为异步（AC-28）：提交后返回 taskId，页面轮询进度，不再让 HTTP 连接干等十几秒；
 * - 执行结果如实展示抓取/入库/跳过/拒绝四类计数，失败原因不隐藏（AC-04/AC-29）；
 * - 三态显式：加载骨架、空态、错误态。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const tasks = ref<CollectionTask[]>([])
const summary = ref<CollectionSummary | null>(null)
const summaryError = ref<string | null>(null)

const dialogVisible = ref(false)
const submitting = ref(false)
const formError = ref<string | null>(null)
const form = reactive<CreateCollectionTaskPayload>({
  taskName: '', sourceId: 1, mode: 'MANUAL', sourceType: '', legalBasis: '', cronExpr: '', sourceConfig: ''
})

/** 数据源配置：结构化输入，提交时拼成后端要求的 JSON，避免让人手写 JSON 出错。 */
const sourceForm = reactive({
  adapter: 'EXCEL_DATASET',
  path: '',
  url: '',
  limit: 20000,
  dimension: 'POSITION'
})

const runningId = ref<number | null>(null)
const predictAfter = ref(true)
const lastRun = ref<CollectionRun | null>(null)
const execError = ref<string | null>(null)

/** 异步采集进度（AC-28）：taskId + 百分比 + 状态，轮询 /tasks/{id} 更新。 */
const job = ref<{ taskId: number; progress: number; status: string } | null>(null)
const jobRunning = computed(() => job.value !== null && runningId.value !== null)
let pollTimer: ReturnType<typeof setTimeout> | null = null

const historyVisible = ref(false)
const historyLoading = ref(false)
const history = ref<CollectionRun[]>([])
const historyTaskName = ref('')

/** 后端白名单（INV-09 / OPEN-06）：非公开来源会被拒绝，前端限选避免误填 */
const SOURCE_TYPES = ['公开渠道', '招聘平台公开信息', '行业资料', '统计公开数据', '采购人提供资料', '数据集文件']
const ADAPTERS = [
  { value: 'EXCEL_DATASET', label: 'Excel 数据集（服务端路径）' },
  { value: 'CSV_DATASET', label: 'CSV 数据集（服务端路径）' },
  { value: 'HTTP_JSON', label: '公开站点 JSON 接口（需白名单）' }
]
const DIMENSIONS = [
  { value: 'POSITION', label: '岗位' },
  { value: 'REGION', label: '城市/区域' },
  { value: 'SKILL', label: '技能' }
]

const isHttp = computed(() => sourceForm.adapter === 'HTTP_JSON')
const persistMode = computed(() => summary.value?.persistence ?? 'unknown')

async function load() {
  loading.value = true
  error.value = null
  try {
    tasks.value = await listCollectionTasks()
  } catch (e) {
    tasks.value = []
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
}

async function loadSummary() {
  summaryError.value = null
  try {
    summary.value = await getCollectionSummary()
  } catch (e) {
    summary.value = null
    summaryError.value = e instanceof Error ? e.message : '未知错误'
  }
}

function openCreate() {
  formError.value = null
  form.taskName = ''
  form.sourceId = 1
  form.mode = 'MANUAL'
  form.sourceType = '数据集文件'
  form.legalBasis = '由采购人提供的公开招聘数据集，已脱敏企业联系方式，仅用于人才需求统计分析'
  form.cronExpr = ''
  sourceForm.adapter = 'EXCEL_DATASET'
  sourceForm.path = ''
  sourceForm.url = ''
  sourceForm.limit = 20000
  sourceForm.dimension = 'POSITION'
  dialogVisible.value = true
}

function buildSourceConfig(): string {
  const cfg: Record<string, unknown> = {
    adapter: sourceForm.adapter,
    limit: Number(sourceForm.limit) || 20000,
    dimension: sourceForm.dimension
  }
  if (isHttp.value) {
    cfg.url = sourceForm.url.trim()
  } else {
    cfg.path = sourceForm.path.trim()
  }
  return JSON.stringify(cfg)
}

async function submitCreate() {
  formError.value = null
  if (!form.taskName.trim() || !form.sourceType.trim() || !form.legalBasis.trim()) {
    formError.value = '任务名称、来源类型与合法依据均为必填项'
    return
  }
  if (!form.sourceId || Number(form.sourceId) <= 0) {
    formError.value = '数据源 ID 必填且须为正整数（采集任务须绑定数据源）'
    return
  }
  if (form.mode === 'SCHEDULED' && !form.cronExpr?.trim()) {
    formError.value = '定时采集模式须填写 Cron 表达式'
    return
  }
  if (isHttp.value && !sourceForm.url.trim()) {
    formError.value = 'HTTP 适配器须填写公开数据地址（域名需在服务端白名单内）'
    return
  }
  if (!isHttp.value && !sourceForm.path.trim()) {
    formError.value = '数据集适配器须填写服务端可读的文件路径'
    return
  }
  form.sourceConfig = buildSourceConfig()
  submitting.value = true
  try {
    await createCollectionTask({ ...form })
    dialogVisible.value = false
    await load()
    await loadSummary()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '创建失败'
  } finally {
    submitting.value = false
  }
}

async function execute(row: CollectionTask) {
  runningId.value = row.id
  execError.value = null
  lastRun.value = null
  job.value = { taskId: 0, progress: 0, status: 'RUNNING' }
  try {
    const submitted = await runCollectionTask(row.id, predictAfter.value)
    job.value = { taskId: submitted.taskId, progress: submitted.progress ?? 0, status: submitted.status }
    const finished = await pollJob(row.id, submitted.taskId)
    if (finished.status !== 'DONE') {
      execError.value = finished.errorContext || '采集失败（详见执行历史）'
    } else {
      const result = parsePayload(finished.payload)
      const runs = await listCollectionRuns(row.id, 1)
      lastRun.value = runs.length ? runs[0] : null
      ElMessage.success(
        `采集完成：入库 ${result.insertedCount ?? 0} 条，重复跳过 ${result.duplicateCount ?? 0} 条` +
        (result.mappedPoints !== undefined ? `；知识点已对齐 ${result.mappedPoints} 项` : '')
      )
    }
    await load()
    await loadSummary()
  } catch (e) {
    execError.value = e instanceof Error ? e.message : '执行失败'
  } finally {
    runningId.value = null
    job.value = null
    if (pollTimer) { clearTimeout(pollTimer); pollTimer = null }
  }
}

/** 轮询异步任务，直到 DONE/FAILED（最长 10 分钟，超时显式报错而不是无限转圈）。 */
async function pollJob(taskId: number, asyncTaskId: number) {
  const deadline = Date.now() + 10 * 60 * 1000
  while (Date.now() < deadline) {
    await new Promise((resolve) => { pollTimer = setTimeout(resolve, 1000) })
    const task = await getAsyncTask(asyncTaskId)
    job.value = { taskId: asyncTaskId, progress: task.progress, status: task.status }
    if (task.status === 'DONE' || task.status === 'FAILED' || task.status === 'DEAD_LETTER') {
      return task
    }
  }
  throw new Error('采集执行超过 10 分钟仍未完成，请到执行历史核对结果（任务 ' + taskId + '）')
}

function parsePayload(payload: string | null): Record<string, number | string> {
  if (!payload) return {}
  try {
    return JSON.parse(payload) as Record<string, number | string>
  } catch {
    return {}
  }
}

async function openHistory(row: CollectionTask) {
  historyTaskName.value = row.taskName
  historyVisible.value = true
  historyLoading.value = true
  history.value = []
  try {
    history.value = await listCollectionRuns(row.id, 20)
  } catch (e) {
    execError.value = e instanceof Error ? e.message : '加载执行历史失败'
  } finally {
    historyLoading.value = false
  }
}

function statusType(status: string) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'PARTIAL') return 'warning'
  if (status === 'FAILED') return 'danger'
  return 'info'
}

/** 从 sourceConfig 里取出人可读的数据源位置，避免让用户点开才知道抓的是什么。 */
function dataSourceText(config: string | null): string {
  if (!config) return '未配置'
  try {
    const c = JSON.parse(config) as { path?: string; url?: string; adapter?: string }
    return c.path || c.url || c.adapter || '未配置'
  } catch {
    return config
  }
}

function statusText(status: string) {
  const map: Record<string, string> = {
    SUCCESS: '成功', PARTIAL: '部分成功', FAILED: '失败', RUNNING: '执行中'
  }
  return map[status] || status
}

onMounted(async () => {
  await Promise.all([load(), loadSummary()])
})

onUnmounted(() => {
  if (pollTimer) { clearTimeout(pollTimer); pollTimer = null }
})
</script>

<template>
  <div class="collection-page">
    <!-- 入库概览：直接回答"采到的是什么规模的数据" -->
    <el-card class="summary-card">
      <template #header>
        <div class="card-header">
          <span>数据概览</span>
          <el-tag :type="persistMode === 'jdbc' ? 'success' : 'warning'" size="small">
            {{ persistMode === 'jdbc' ? '已持久化（重启不丢）' : '内存模式（重启会丢）' }}
          </el-tag>
        </div>
      </template>
      <el-alert v-if="summaryError" :title="`概览加载失败：${summaryError}`" type="error" show-icon :closable="false" />
      <template v-else-if="summary">
        <el-alert v-if="summary.note" :title="summary.note" type="warning" show-icon :closable="false"
                  style="margin-bottom: 12px" />
        <el-row :gutter="12">
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.enterpriseCount ?? 0 }}</div><div class="stat-label">企业</div></div></el-col>
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.positionCount ?? 0 }}</div><div class="stat-label">岗位</div></div></el-col>
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.demandCount ?? 0 }}</div><div class="stat-label">招聘需求</div></div></el-col>
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.skillCount ?? 0 }}</div><div class="stat-label">技能记录</div></div></el-col>
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.taskCount ?? 0 }}</div><div class="stat-label">采集任务</div></div></el-col>
          <el-col :span="4"><div class="stat"><div class="stat-value">{{ summary.runCount ?? 0 }}</div><div class="stat-label">执行次数</div></div></el-col>
        </el-row>
        <p class="muted" style="margin-top: 8px">
          技能标签库 {{ summary.skillTagCount ?? 0 }} 个（由采集数据聚合，供课程知识点对齐） ·
          知识点 {{ summary.knowledgePointCount ?? 0 }} 个 ·
          适配器 {{ (summary.adapters || []).join(' / ') }}
        </p>
      </template>
      <el-skeleton v-else :rows="1" animated />
    </el-card>

    <el-card style="margin-top: 12px">
      <template #header>
        <div class="card-header">
          <span>数据采集任务</span>
          <div>
            <el-checkbox v-model="predictAfter" style="margin-right: 12px">执行后立即用真实数据预测</el-checkbox>
            <el-button type="primary" size="small" @click="openCreate">新建任务</el-button>
          </div>
        </div>
      </template>

      <el-alert :closable="false" type="info" style="margin-bottom: 12px"
                title="仅接入合法公开数据源；执行时会重新校验 robots.txt 与主机白名单，来源类型与合法依据缺失将被拒绝" />

      <el-alert v-if="execError" :title="`执行失败：${execError}`" type="error" show-icon
                :closable="false" style="margin-bottom: 12px" />

      <!-- 异步采集进度（AC-28）：提交即返回，进度条实时反映后台执行到哪一步 -->
      <div v-if="jobRunning" class="job-box">
        <div class="job-line">
          <span>异步采集执行中</span>
          <span class="muted">任务 #{{ job?.taskId || '—' }}</span>
        </div>
        <el-progress :percentage="job?.progress ?? 0" :stroke-width="10" striped striped-flow />
        <p class="muted">页面可继续操作，完成后自动刷新数据概览；进度也会写入任务表，刷新页面不丢。</p>
      </div>

      <el-alert v-if="lastRun" :type="lastRun.status === 'FAILED' ? 'error' : lastRun.status === 'PARTIAL' ? 'warning' : 'success'"
                :closable="false" show-icon style="margin-bottom: 12px"
                :title="`本次执行：抓取 ${lastRun.fetchedCount} 条 · 入库 ${lastRun.insertedCount} 条 · 重复跳过 ${lastRun.duplicateCount} 条 · 拒绝 ${lastRun.rejectedCount} 条 · 企业 ${lastRun.entityCount} 家 · 岗位 ${lastRun.positionCount} 个`"
                :description="lastRun.errorMessage || undefined" />

      <el-skeleton v-if="loading" :rows="6" animated />
      <el-alert v-else-if="error" :title="`加载失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="tasks.length === 0" description="暂无采集任务，点击右上角新建" />
      <el-table v-else :data="tasks" size="small" border>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="taskName" label="任务名称" min-width="160" />
        <el-table-column prop="sourceType" label="来源类型" width="130" />
        <el-table-column prop="mode" label="模式" width="80" />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'RUNNING' ? 'warning' : 'info'">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="数据源" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="muted">{{ dataSourceText(row.sourceConfig) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="lastRunSummary" label="最近执行结果" min-width="240">
          <template #default="{ row }">
            <span v-if="row.lastRunSummary">{{ row.lastRunSummary }}</span>
            <span v-else class="muted">尚未执行</span>
          </template>
        </el-table-column>
        <el-table-column prop="legalBasis" label="合法依据" min-width="180" show-overflow-tooltip />
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small"
                       :loading="runningId === row.id" :disabled="runningId !== null" @click="execute(row)">
              执行采集
            </el-button>
            <el-button link size="small" @click="openHistory(row)">历史</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" title="新建采集任务" width="560px">
      <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false"
                style="margin-bottom: 12px" />
      <el-form :model="form" label-width="110px">
        <el-form-item label="任务名称" required>
          <el-input v-model="form.taskName" placeholder="如：2024 年公开招聘数据集导入" />
        </el-form-item>
        <el-form-item label="采集模式" required>
          <el-select v-model="form.mode" style="width: 160px">
            <el-option label="手动" value="MANUAL" />
            <el-option label="定时" value="SCHEDULED" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.mode === 'SCHEDULED'" label="Cron 表达式" required>
          <el-input v-model="form.cronExpr" placeholder="如：0 0 2 * * ?" />
        </el-form-item>
        <el-form-item label="数据源 ID" required>
          <el-input-number v-model="form.sourceId" :min="1" :step="1" style="width: 160px" />
          <span class="hint">V10 已内置 3 个数据源（1 数据集 / 2 统计 / 3 公开接口）</span>
        </el-form-item>
        <el-form-item label="适配器" required>
          <el-select v-model="sourceForm.adapter" style="width: 100%">
            <el-option v-for="a in ADAPTERS" :key="a.value" :label="a.label" :value="a.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!isHttp" label="文件路径" required>
          <el-input v-model="sourceForm.path" placeholder="/opt/talent/data/xxx.xlsx" />
        </el-form-item>
        <el-form-item v-else label="数据地址" required>
          <el-input v-model="sourceForm.url" placeholder="https://example.com/jobs.json" />
        </el-form-item>
        <el-form-item label="最大条数">
          <el-input-number v-model="sourceForm.limit" :min="1" :step="1000" style="width: 160px" />
        </el-form-item>
        <el-form-item label="预测维度">
          <el-select v-model="sourceForm.dimension" style="width: 160px">
            <el-option v-for="d in DIMENSIONS" :key="d.value" :label="d.label" :value="d.value" />
          </el-select>
          <span class="hint">勾选"执行后立即预测"时按该维度聚合</span>
        </el-form-item>
        <el-form-item label="来源类型" required>
          <el-select v-model="form.sourceType" style="width: 220px" placeholder="仅限合法公开来源">
            <el-option v-for="t in SOURCE_TYPES" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="合法依据" required>
          <el-input v-model="form.legalBasis" type="textarea" :rows="2"
                    placeholder="说明数据来源合法性与使用边界（采集前置条件）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="historyVisible" :title="`执行历史 · ${historyTaskName}`" size="720px">
      <el-skeleton v-if="historyLoading" :rows="5" animated />
      <el-empty v-else-if="history.length === 0" description="暂无执行记录" />
      <el-table v-else :data="history" size="small" border>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="adapter" label="适配器" width="130" />
        <el-table-column prop="startedAt" label="开始时间" width="160" />
        <el-table-column prop="fetchedCount" label="抓取" width="70" />
        <el-table-column prop="insertedCount" label="入库" width="70" />
        <el-table-column prop="duplicateCount" label="重复" width="70" />
        <el-table-column prop="rejectedCount" label="拒绝" width="70" />
        <el-table-column prop="errorMessage" label="说明" min-width="200" show-overflow-tooltip />
      </el-table>
    </el-drawer>
  </div>
</template>

<style scoped>
.collection-page { padding: 8px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.hint { margin-left: 10px; font-size: 12px; color: #909399; }
.muted { color: #909399; font-size: 12px; }
.stat { text-align: center; padding: 8px 0; background: #F7F9FC; border-radius: 6px; }
.stat-value { font-size: 22px; font-weight: 600; color: #303133; }
.stat-label { font-size: 12px; color: #909399; margin-top: 2px; }
.job-box { margin-bottom: 12px; padding: 10px 12px; background: #F7F9FC; border-radius: 6px; }
.job-line { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px; }
</style>
