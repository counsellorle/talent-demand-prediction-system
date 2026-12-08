<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  listCollectionTasks, getCollectionSummary, runCollectionTask, getAsyncTask, listCollectionRuns,
  createCollectionTask, getImportLimits, uploadDataset,
  type CollectionTask, type CollectionSummary, type CollectionRun, type AsyncTaskView,
  type ImportLimits, type ImportResult
} from '@/api/collection'
import { queryDemandInsight, type DemandRow } from '@/api/overview'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import AppIcon from '@/components/AppIcon.vue'
import { can } from '@/utils/perm'

/**
 * 数据导入与分析（原型 6）。
 * 左侧是导入链路与入库样本，右侧是导入日志、字段映射与持久化状态；
 * 执行采集走异步任务（提交 → 轮询进度 → 回读批次结果），失败原因原样展示，不静默。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const tasks = ref<CollectionTask[]>([])
const summary = ref<CollectionSummary | null>(null)
const preview = ref<DemandRow[]>([])
const previewError = ref<string | null>(null)

const runningId = ref<number | null>(null)
const predictAfter = ref(false)
const progress = ref(0)
const progressText = ref('')
let timer: ReturnType<typeof setInterval> | null = null

const historyVisible = ref(false)
const historyTask = ref<CollectionTask | null>(null)
const historyRuns = ref<CollectionRun[]>([])
const historyLoading = ref(false)

/* ---------------- 上传导入（M9）：真正的文件上传入口 + 大小/行数硬限制 ---------------- */
const importVisible = ref(false)
const importLimits = ref<ImportLimits | null>(null)
const importFile = ref<File | null>(null)
const importProgress = ref(0)
const importing = ref(false)
const importResult = ref<ImportResult | null>(null)
const importPollText = ref('')
let importTimer: ReturnType<typeof setInterval> | null = null

const createVisible = ref(false)
const creating = ref(false)
const form = reactive({
  taskName: '',
  adapter: 'EXCEL_DATASET',
  target: '',
  limit: 20000,
  sourceType: '数据集文件',
  legalBasis: '由采购人提供或公开发布的招聘数据集，不含个人隐私字段，仅用于人才需求统计分析',
  createdBy: null as number | null
})

const ADAPTER_LABEL: Record<string, string> = {
  EXCEL_DATASET: 'Excel 数据集',
  CSV_DATASET: 'CSV 数据集',
  HTTP_JSON: 'HTTP JSON'
}
const RUN_STATUS: Record<string, { text: string; type: 'success' | 'warning' | 'danger' | 'info' }> = {
  SUCCESS: { text: '成功', type: 'success' },
  PARTIAL: { text: '部分成功', type: 'warning' },
  FAILED: { text: '失败', type: 'danger' },
  RUNNING: { text: '执行中', type: 'info' }
}
const FIELD_LABEL: Record<string, string> = {
  enterpriseName: '企业名称', positionName: '岗位名称', province: '省', city: '城市', region: '区域',
  industry: '行业', salaryMin: '薪资下限', salaryMax: '薪资上限', salary: '薪资（区间文本）',
  education: '学历要求', experience: '经验要求', headcount: '招聘人数', date: '需求日期',
  description: '岗位描述', category: '岗位类别', sourceRef: '来源引用'
}

const latestRun = computed(() => summary.value?.latestRun ?? null)
const persistenceText = computed(() =>
  summary.value?.persistence === 'jdbc' ? '已落库（MySQL）' : '内存模式（重启丢失）')

/** 导入链路四步状态：由最近批次的结果推导，不预设"成功"。 */
const steps = computed(() => {
  const run = latestRun.value
  const state = (step: 'upload' | 'validate' | 'map' | 'ingest') => {
    if (!run) return 'idle'
    if (run.status === 'FAILED') return step === 'upload' ? 'done' : 'error'
    if (run.status === 'PARTIAL') return step === 'ingest' ? 'warn' : 'done'
    if (run.status === 'RUNNING') return step === 'upload' ? 'done' : 'running'
    return 'done'
  }
  return [
    { key: 'upload', label: '上传数据源', desc: run ? (ADAPTER_LABEL[run.adapter] ?? run.adapter) : '等待批次', state: state('upload') },
    { key: 'validate', label: '格式与字段校验', desc: run ? `拒绝 ${run.rejectedCount} 条` : '—', state: state('validate') },
    { key: 'map', label: '字段映射与归一化', desc: run ? `${run.entityCount} 家企业 / ${run.positionCount} 个岗位` : '—', state: state('map') },
    { key: 'ingest', label: '幂等入库', desc: run ? `新增 ${run.insertedCount} · 跳过 ${run.duplicateCount}` : '—', state: state('ingest') }
  ] as Array<{ key: string; label: string; desc: string; state: string }>
})

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    const [ts, sm] = await Promise.all([listCollectionTasks(), getCollectionSummary()])
    tasks.value = ts
    summary.value = sm
  } catch (e) {
    error.value = e instanceof Error ? e.message : '数据加载失败'
  } finally {
    loading.value = false
  }
  try {
    const insight = await queryDemandInsight({ limit: 8 })
    preview.value = insight.rows
    previewError.value = insight.available ? null : (insight.note ?? '暂无入库样本')
  } catch (e) {
    preview.value = []
    previewError.value = e instanceof Error ? e.message : '样本加载失败'
  }
}

function stopPolling(): void {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

async function pollTask(taskId: number): Promise<void> {
  try {
    const t: AsyncTaskView = await getAsyncTask(taskId)
    progress.value = t.progress
    progressText.value = t.status === 'DONE' ? '采集完成，正在回读批次结果'
      : t.status === 'FAILED' ? '采集失败'
        : `采集执行中（${t.progress}%）`
    if (t.status === 'DONE' || t.status === 'FAILED' || t.status === 'DEAD_LETTER') {
      stopPolling()
      runningId.value = null
      if (t.status === 'DONE') {
        ElMessage.success('采集完成，已刷新入库统计')
      } else {
        ElMessage.error(`采集失败：${t.errorContext || '未知原因'}`)
      }
      await load()
    }
  } catch (e) {
    stopPolling()
    runningId.value = null
    ElMessage.error(e instanceof Error ? e.message : '进度查询失败')
  }
}

async function execute(row: CollectionTask): Promise<void> {
  runningId.value = row.id
  progress.value = 0
  progressText.value = '已提交，等待执行'
  try {
    const job = await runCollectionTask(row.id, predictAfter.value)
    progress.value = job.progress
    progressText.value = `已提交异步任务 #${job.taskId}，等待执行`
    stopPolling()
    timer = setInterval(() => pollTask(job.taskId), 1500)
    await pollTask(job.taskId)
  } catch (e) {
    runningId.value = null
    ElMessage.error(e instanceof Error ? e.message : '提交失败')
  }
}

async function openHistory(row: CollectionTask): Promise<void> {
  historyTask.value = row
  historyVisible.value = true
  historyLoading.value = true
  historyRuns.value = []
  try {
    historyRuns.value = await listCollectionRuns(row.id, 20)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '历史加载失败')
  } finally {
    historyLoading.value = false
  }
}

async function submitCreate(): Promise<void> {
  if (!form.taskName.trim() || !form.target.trim()) {
    ElMessage.warning('请填写任务名称与数据源地址')
    return
  }
  if (!form.createdBy) {
    ElMessage.warning('请填写操作人工号（任务归属与审计追溯）')
    return
  }
  creating.value = true
  try {
    const config: Record<string, unknown> = {
      adapter: form.adapter,
      limit: form.limit,
      dimension: 'POSITION'
    }
    config[form.adapter === 'HTTP_JSON' ? 'url' : 'path'] = form.target.trim()
    await createCollectionTask({
      taskName: form.taskName.trim(),
      mode: 'MANUAL',
      sourceType: form.sourceType,
      legalBasis: form.legalBasis.trim(),
      sourceConfig: JSON.stringify(config),
      createdBy: form.createdBy
    })
    ElMessage.success('采集任务已创建')
    createVisible.value = false
    form.taskName = ''
    form.target = ''
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '创建失败')
  } finally {
    creating.value = false
  }
}

async function openImport(): Promise<void> {
  importVisible.value = true
  importResult.value = null
  importFile.value = null
  importProgress.value = 0
  importPollText.value = ''
  if (!importLimits.value) {
    try {
      importLimits.value = await getImportLimits()
    } catch (e) {
      ElMessage.error(e instanceof Error ? e.message : '上传限制读取失败')
    }
  }
}

/** 前端先拦一道：格式与大小不合规时直接提示，不必等传完才报错。 */
function onFileChange(file: { raw?: File }): void {
  const raw = file.raw
  if (!raw) return
  const name = raw.name.toLowerCase()
  if (!name.endsWith('.csv') && !name.endsWith('.xlsx')) {
    ElMessage.warning('仅支持 .csv 与 .xlsx（.xls 请另存为 .xlsx）')
    importFile.value = null
    return
  }
  const limits = importLimits.value
  if (limits && raw.size > limits.maxFileBytes) {
    ElMessage.error(`文件 ${(raw.size / 1048576).toFixed(1)}MB，超过上限 ${limits.maxFileMb}MB`)
    importFile.value = null
    return
  }
  importFile.value = raw
}

/** 下载导入模板：必填两列（企业名称/岗位名称）+ 常用可选列，避免"传上去一条都进不了库"。 */
function downloadTemplate(): void {
  const header = ['企业名称', '岗位名称', '城市', '学历要求', '经验要求', '月薪下限', '月薪上限', '招聘人数', '需求日期', '技能要求', '岗位描述']
  const sample = ['示例科技有限公司', 'Java 开发工程师', '南京', '本科', '3-5年', '12000', '18000', '2', '2026-12-01', 'Java;MySQL;Spring Boot', '负责后端服务开发与维护']
  const csv = [header, sample]
    .map(cols => cols.map(c => `"${String(c).replace(/"/g, '""')}"`).join(','))
    .join('\r\n')
  const blob = new Blob([`\ufeff${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = '人才需求导入模板.csv'
  a.click()
  URL.revokeObjectURL(url)
}

function stopImportPolling(): void {
  if (importTimer) {
    clearInterval(importTimer)
    importTimer = null
  }
}

async function pollImport(taskId: number): Promise<void> {
  try {
    const t = await getAsyncTask(taskId)
    importProgress.value = t.progress
    importPollText.value = t.status === 'DONE' ? '导入完成，已刷新入库统计'
      : t.status === 'FAILED' ? '导入失败'
        : `入库执行中（${t.progress}%）`
    if (t.status === 'DONE' || t.status === 'FAILED' || t.status === 'DEAD_LETTER') {
      stopImportPolling()
      importing.value = false
      if (t.status === 'DONE') {
        ElMessage.success('导入完成，数据已入库')
      } else {
        ElMessage.error(`导入失败：${t.errorContext || '未知原因'}`)
      }
      await load()
    }
  } catch (e) {
    stopImportPolling()
    importing.value = false
    ElMessage.error(e instanceof Error ? e.message : '进度查询失败')
  }
}

async function submitImport(): Promise<void> {
  if (!importFile.value) {
    ElMessage.warning('请先选择 CSV 或 XLSX 文件')
    return
  }
  importing.value = true
  importProgress.value = 0
  importPollText.value = '正在上传'
  importResult.value = null
  try {
    const res = await uploadDataset(importFile.value, p => {
      importProgress.value = p
      importPollText.value = p < 100 ? `上传中 ${p}%` : '上传完成，正在校验与入库'
    })
    importResult.value = res
    if (res.async && res.taskId) {
      importPollText.value = '已提交异步入库，等待执行'
      stopImportPolling()
      importTimer = setInterval(() => pollImport(res.taskId as number), 1500)
      await pollImport(res.taskId)
    } else {
      importing.value = false
      ElMessage.success(res.message)
    }
    await load()
  } catch (e) {
    importing.value = false
    ElMessage.error(e instanceof Error ? e.message : '导入失败')
  }
}

function adapterOf(row: CollectionTask): string {
  const m = (row.sourceConfig ?? '').match(/"adapter"\s*:\s*"([A-Z_]+)"/)
  return m ? (ADAPTER_LABEL[m[1]] ?? m[1]) : '—'
}

onMounted(load)
onBeforeUnmount(() => {
  stopPolling()
  stopImportPolling()
})
</script>

<template>
  <div class="page">
    <PageHeader title="数据导入与分析"
                subtitle="接入合法公开数据集（Excel / CSV / HTTP JSON），经校验、字段映射与幂等入库后进入分析链路">
      <template #actions>
        <el-checkbox v-model="predictAfter" label="采集后运行预测" size="default" />
        <el-button @click="load"><AppIcon name="refresh" :size="14" style="margin-right: 4px" />刷新</el-button>
        <el-button v-if="can('COLLECTION_CONFIG')" @click="createVisible = true">
          <AppIcon name="plus" :size="14" style="margin-right: 4px" />新建采集任务
        </el-button>
        <el-button v-if="can('COLLECTION_CONFIG')" type="primary" @click="openImport">
          <AppIcon name="download" :size="14" style="margin-right: 4px" />导入数据
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="`加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <div class="kpi-grid">
      <StatCard label="采集任务数" :value="summary?.taskCount" unit="个" icon="import" tone="blue" :loading="loading"
                note="Excel / CSV / HTTP 三类适配器" />
      <StatCard label="已入库招聘需求" :value="summary?.demandCount" unit="条" icon="database" tone="violet" :loading="loading"
                :note="`企业 ${summary?.enterpriseCount ?? 0} 家 · 岗位 ${summary?.positionCount ?? 0} 个`" />
      <StatCard label="执行批次数" :value="summary?.runCount" unit="次" icon="refresh" tone="green" :loading="loading"
                :note="latestRun ? `最近批次 #${latestRun.id}：${RUN_STATUS[latestRun.status]?.text ?? latestRun.status}` : '尚未执行'" />
      <StatCard label="技能记录" :value="summary?.skillCount" unit="条" icon="spark" tone="orange" :loading="loading"
                :note="`技能标签 ${summary?.skillTagCount ?? 0} 个 · 知识点 ${summary?.knowledgePointCount ?? 0} 个`" />
    </div>

    <el-alert v-if="runningId !== null" type="info" :closable="false" class="alert progress-alert">
      <div class="progress-row">
        <span>{{ progressText }}</span>
        <el-progress :percentage="progress" :stroke-width="8" style="flex: 1" />
      </div>
    </el-alert>

    <el-row :gutter="14" class="row">
      <el-col :span="15">
        <SectionCard title="导入链路"
                     :subtitle="latestRun ? `最近批次 #${latestRun.id} · ${ADAPTER_LABEL[latestRun.adapter] ?? latestRun.adapter}` : '尚未执行任何批次'">
          <div class="steps">
            <div v-for="(s, i) in steps" :key="s.key" class="step" :class="s.state">
              <div class="step-dot">
                <AppIcon :name="s.state === 'done' ? 'check' : s.state === 'error' || s.state === 'warn' ? 'warn' : 'clock'" :size="12" />
              </div>
              <div class="step-text">
                <span class="step-label">{{ i + 1 }}. {{ s.label }}</span>
                <span class="step-desc">{{ s.desc }}</span>
              </div>
            </div>
          </div>

          <div class="preview-head">
            <span>入库样本预览</span>
            <span class="muted">按需求日期倒序，展示最近 8 条</span>
          </div>
          <el-alert v-if="previewError" :title="previewError" type="info" :closable="false" show-icon />
          <el-table v-else :data="preview" size="small" max-height="260">
            <el-table-column prop="name" label="岗位" min-width="170" show-overflow-tooltip />
            <el-table-column prop="city" label="城市" width="80" />
            <el-table-column prop="education" label="学历" width="90" />
            <el-table-column prop="salaryText" label="月薪" width="110" align="right" />
            <el-table-column label="技能" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">
                <span v-if="row.skills">{{ row.skills.replace(/,/g, ' · ') }}</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column prop="demandDate" label="需求日期" width="105" />
          </el-table>
        </SectionCard>
      </el-col>

      <el-col :span="9">
        <SectionCard title="导入日志" subtitle="最近采集批次结果">
          <template #actions>
            <el-tag size="small" :type="summary?.persistence === 'jdbc' ? 'success' : 'warning'" effect="plain">
              {{ persistenceText }}
            </el-tag>
          </template>
          <div v-if="summary?.note" class="persist-note">{{ summary.note }}</div>
          <div v-if="summary?.latestRun" class="log-list">
            <div class="log-item" :class="summary.latestRun.status.toLowerCase()">
              <div class="log-top">
                <span class="log-title">批次 #{{ summary.latestRun.id }}</span>
                <el-tag size="small" :type="RUN_STATUS[summary.latestRun.status]?.type ?? 'info'">
                  {{ RUN_STATUS[summary.latestRun.status]?.text ?? summary.latestRun.status }}
                </el-tag>
              </div>
              <div class="log-meta">
                抓取 {{ summary.latestRun.fetchedCount }} · 新增 {{ summary.latestRun.insertedCount }}
                · 跳过 {{ summary.latestRun.duplicateCount }} · 拒绝 {{ summary.latestRun.rejectedCount }}
              </div>
              <div class="log-meta">{{ summary.latestRun.finishedAt ?? summary.latestRun.startedAt }}</div>
              <div v-if="summary.latestRun.errorMessage" class="log-error">{{ summary.latestRun.errorMessage }}</div>
            </div>
          </div>
          <el-empty v-else description="暂无导入日志" :image-size="56" />
        </SectionCard>

        <SectionCard title="字段映射" subtitle="标准字段（导入时按列名别名自动识别）" class="row">
          <div class="fields">
            <span v-for="f in summary?.fields ?? []" :key="f" class="field-chip">
              {{ FIELD_LABEL[f] ?? f }}<i>{{ f }}</i>
            </span>
          </div>
          <p class="note">列名无法识别时，可在任务的 sourceConfig 中用 columns 显式指定列映射；解析失败一律置空，不猜测数值。</p>
        </SectionCard>
      </el-col>
    </el-row>

    <SectionCard title="采集任务" :subtitle="`共 ${tasks.length} 个 · 异步执行，进度可轮询`" :padded="false" class="row">
      <el-table :data="tasks" size="small" v-loading="loading">
        <el-table-column prop="taskName" label="任务名称" min-width="170" show-overflow-tooltip />
        <el-table-column prop="sourceType" label="来源类型" width="96" />
        <el-table-column label="适配器" width="88">
          <template #default="{ row }">{{ adapterOf(row) }}</template>
        </el-table-column>
        <el-table-column prop="mode" label="模式" width="70" />
        <el-table-column label="状态" width="78">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'RUNNING' ? 'warning' : 'info'" effect="plain">
              {{ row.status === 'RUNNING' ? '执行中' : '空闲' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastRunAt" label="最近执行" width="138" />
        <el-table-column prop="lastRunSummary" label="最近结果" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="138" fixed="right">
          <template #default="{ row }">
            <el-button v-if="can('COLLECTION_CONFIG')" link type="primary" size="small" :loading="runningId === row.id"
                       :disabled="runningId !== null" @click="execute(row)">执行采集</el-button>
            <el-button link size="small" @click="openHistory(row)">历史</el-button>
          </template>
        </el-table-column>
        <template #empty><el-empty description="暂无采集任务" :image-size="56" /></template>
      </el-table>
    </SectionCard>

    <el-drawer v-model="historyVisible" :title="`执行历史 · ${historyTask?.taskName ?? ''}`" size="46%">
      <el-table :data="historyRuns" size="small" v-loading="historyLoading">
        <el-table-column prop="id" label="批次" width="64" />
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag size="small" :type="RUN_STATUS[row.status]?.type ?? 'info'">
              {{ RUN_STATUS[row.status]?.text ?? row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="fetchedCount" label="抓取" width="76" align="right" />
        <el-table-column prop="insertedCount" label="新增" width="76" align="right" />
        <el-table-column prop="duplicateCount" label="跳过" width="76" align="right" />
        <el-table-column prop="rejectedCount" label="拒绝" width="70" align="right" />
        <el-table-column prop="finishedAt" label="完成时间" width="160" />
        <el-table-column prop="errorMessage" label="失败原因" min-width="160" show-overflow-tooltip />
        <template #empty><el-empty description="暂无执行记录" :image-size="56" /></template>
      </el-table>
    </el-drawer>

    <el-dialog v-model="createVisible" title="新建采集任务" width="560px">
      <el-form label-width="96px">
        <el-form-item label="任务名称"><el-input v-model="form.taskName" placeholder="如：2025 年公开招聘数据集导入" /></el-form-item>
        <el-form-item label="适配器">
          <el-select v-model="form.adapter" style="width: 100%">
            <el-option value="EXCEL_DATASET" label="Excel 数据集（.xlsx）" />
            <el-option value="CSV_DATASET" label="CSV 数据集（.csv）" />
            <el-option value="HTTP_JSON" label="HTTP JSON（需在白名单内且 robots 允许）" />
          </el-select>
        </el-form-item>
        <el-form-item :label="form.adapter === 'HTTP_JSON' ? '数据 URL' : '文件路径'">
          <el-input v-model="form.target"
                    :placeholder="form.adapter === 'HTTP_JSON' ? 'https://…/jobs.json' : '/opt/talent/data/xxx.xlsx'" />
        </el-form-item>
        <el-form-item label="行数上限">
          <el-input-number v-model="form.limit" :min="1" :max="200000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="来源类型">
          <el-select v-model="form.sourceType" style="width: 100%">
            <el-option v-for="t in ['数据集文件', '公开渠道', '招聘平台公开信息', '行业资料', '统计公开数据']"
                       :key="t" :value="t" :label="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="合法依据">
          <el-input v-model="form.legalBasis" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="操作人工号">
          <el-input-number v-model="form.createdBy" :min="1" :controls="false" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建任务</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="导入数据（上传 CSV / XLSX）" width="600px">
      <el-alert type="info" :closable="false" show-icon class="imp-tip"
                :title="importLimits
                  ? `单个文件不超过 ${importLimits.maxFileMb}MB、数据行数不超过 ${importLimits.maxRows.toLocaleString('zh-CN')} 行；仅支持 .csv / .xlsx`
                  : '正在读取上传限制…'" />
      <div class="imp-tools">
        <span class="imp-hint">必填列：企业名称、岗位名称；缺失的行会被拒绝并在结果中说明原因</span>
        <el-button link type="primary" size="small" @click="downloadTemplate">
          <AppIcon name="download" :size="13" style="margin-right: 3px" />下载导入模板
        </el-button>
      </div>
      <el-upload
        drag
        :auto-upload="false"
        :show-file-list="true"
        :limit="1"
        accept=".csv,.xlsx"
        :on-change="onFileChange"
        :on-exceed="() => ElMessage.warning('一次只能导入一个文件')"
        class="imp-upload">
        <div class="imp-drop">
          <AppIcon name="download" :size="26" />
          <div class="imp-title">把 CSV / XLSX 拖到这里，或点击选择</div>
          <div class="imp-sub">入库前会做字段映射、幂等去重与质量评分；超限文件会被拒绝并说明原因</div>
        </div>
      </el-upload>

      <div v-if="importing || importPollText" class="imp-progress">
        <el-progress :percentage="importProgress" :status="importPollText.includes('失败') ? 'exception' : undefined" />
        <p class="imp-status">{{ importPollText }}</p>
      </div>

      <div v-if="importResult" class="imp-result">
        <div class="imp-line"><span>文件</span><b>{{ importResult.fileName }}</b></div>
        <div class="imp-line"><span>大小</span><b>{{ (importResult.sizeBytes / 1024).toFixed(0) }} KB</b></div>
        <div class="imp-line"><span>数据行</span><b>{{ importResult.rows.toLocaleString('zh-CN') }} 行</b></div>
        <div class="imp-line"><span>任务</span><b>#{{ importResult.collectionTaskId }} · {{ importResult.taskName }}</b></div>
        <p class="imp-status">{{ importResult.message }}</p>
      </div>

      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" :disabled="!importFile" @click="submitImport">
          开始导入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.imp-tip { margin-bottom: 12px; }
.imp-tools { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 8px; }
.imp-hint { font-size: 11.5px; color: var(--text-3); }
.imp-upload :deep(.el-upload-dragger) { padding: 22px 16px; }
.imp-drop { display: flex; flex-direction: column; align-items: center; gap: 6px; color: var(--text-3); }
.imp-title { font-size: 13px; color: var(--text); font-weight: 500; }
.imp-sub { font-size: 11.5px; color: var(--text-3); line-height: 1.7; }
.imp-progress { margin-top: 14px; }
.imp-status { margin: 6px 0 0; font-size: 11.5px; color: var(--text-3); }
.imp-result {
  margin-top: 14px; border: 1px solid var(--border); border-radius: 8px;
  padding: 12px 14px; background: #fafcff; display: flex; flex-direction: column; gap: 7px;
}
.imp-line { display: flex; gap: 10px; font-size: 12.5px; }
.imp-line span { color: var(--text-3); width: 48px; flex-shrink: 0; }
.imp-line b { color: var(--text); font-weight: 500; word-break: break-all; }
.alert { margin-bottom: 14px; }
.progress-alert :deep(.el-alert__content) { width: 100%; }
.progress-row { display: flex; align-items: center; gap: 14px; font-size: 12.5px; }
.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.row { margin-top: 14px; }

.steps { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin-bottom: 16px; }
.step {
  display: flex; gap: 8px; align-items: flex-start; padding: 10px;
  border: 1px solid var(--border); border-radius: 8px; background: #fbfcfe;
}
.step-dot {
  width: 22px; height: 22px; border-radius: 50%; flex-shrink: 0;
  display: inline-flex; align-items: center; justify-content: center;
  background: #eef2f8; color: var(--text-3);
}
.step.done .step-dot { background: var(--green-soft); color: var(--green); }
.step.warn .step-dot { background: var(--orange-soft); color: var(--orange); }
.step.error .step-dot { background: var(--red-soft); color: var(--red); }
.step-text { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.step-label { font-size: 11.5px; color: var(--text); font-weight: 500; }
.step-desc { font-size: 10.5px; color: var(--text-3); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.preview-head { display: flex; align-items: baseline; justify-content: space-between; margin: 0 0 8px; }
.preview-head span:first-child { font-size: 12.5px; font-weight: 600; }
.preview-head .muted { font-size: 11px; }

.persist-note { font-size: 11px; color: var(--text-3); margin-bottom: 10px; line-height: 1.6; }
.log-list { display: flex; flex-direction: column; gap: 8px; }
.log-item { border: 1px solid var(--border); border-left: 3px solid var(--green); border-radius: 7px; padding: 10px 11px; }
.log-item.failed { border-left-color: var(--red); }
.log-item.partial { border-left-color: var(--orange); }
.log-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 5px; }
.log-title { font-size: 12px; font-weight: 600; }
.log-meta { font-size: 11px; color: var(--text-3); line-height: 1.7; }
.log-error { font-size: 11px; color: var(--red); margin-top: 4px; line-height: 1.6; }

.fields { display: flex; flex-wrap: wrap; gap: 6px; }
.field-chip {
  font-size: 11px; color: var(--text-2); background: #f7f9fc; border: 1px solid var(--border);
  border-radius: 5px; padding: 4px 7px; display: inline-flex; gap: 4px; align-items: baseline;
}
.field-chip i { font-style: normal; font-size: 9.5px; color: var(--text-3); }
.note { font-size: 11px; color: var(--text-3); line-height: 1.7; margin: 10px 0 0; }
</style>
