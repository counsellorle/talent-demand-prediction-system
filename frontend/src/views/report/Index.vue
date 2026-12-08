<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  generateReport, queryReports, downloadReport,
  type ReportRecord, type ReportFormat
} from '@/api/report'
import { getTask } from '@/api/prediction'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import AppIcon from '@/components/AppIcon.vue'
import { can } from '@/utils/perm'

/**
 * 报告与成果（原型 7）。
 * 报告由真实统计结果生成，三种格式（Word/Excel/PDF）分别可下载；
 * 生成走异步任务，进度与失败原因显式展示（失败不输出损坏文件）。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const reports = ref<ReportRecord[]>([])
const downloading = ref<string | null>(null)

const dialogVisible = ref(false)
const generating = ref(false)
const taskId = ref<number | null>(null)
const progress = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

const form = reactive({
  reportName: `${new Date().getFullYear()} 年度产业人才需求与专业建设分析报告`,
  reportType: 'ANNUAL',
  period: String(new Date().getFullYear()),
  summary: '汇总本年度岗位需求、技能结构、专业调整建议与课程体系更新情况。'
})

const FORMATS: Array<{ key: ReportFormat; label: string }> = [
  { key: 'WORD', label: 'Word' },
  { key: 'EXCEL', label: 'Excel' },
  { key: 'PDF', label: 'PDF' }
]
const STATUS_META: Record<string, { text: string; type: 'success' | 'warning' | 'danger' | 'info' }> = {
  DONE: { text: '已生成', type: 'success' },
  GENERATING: { text: '生成中', type: 'warning' },
  FAILED: { text: '失败', type: 'danger' }
}

const latest = computed(() => reports.value[0] ?? null)
const doneCount = computed(() => reports.value.filter(r => r.status === 'DONE').length)
const failedCount = computed(() => reports.value.filter(r => r.status === 'FAILED').length)
const periods = computed(() => Array.from(new Set(reports.value.map(r => r.period).filter(Boolean))) as string[])

function formatsOf(row: ReportRecord | null): ReportFormat[] {
  if (!row?.fileUrls) return []
  return FORMATS.filter(f => row.fileUrls?.[f.key]).map(f => f.key)
}
function formatLabel(f: ReportFormat): string {
  return FORMATS.find(x => x.key === f)?.label ?? f
}

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    reports.value = await queryReports()
  } catch (e) {
    reports.value = []
    error.value = e instanceof Error ? e.message : '报告列表加载失败'
  } finally {
    loading.value = false
  }
}

function stopPolling(): void {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

async function pollTask(id: number): Promise<void> {
  try {
    const t = await getTask(id)
    progress.value = t.progress
    if (t.status === 'DONE' || t.status === 'FAILED' || t.status === 'DEAD_LETTER') {
      stopPolling()
      generating.value = false
      if (t.status === 'DONE') {
        ElMessage.success('报告生成完成')
      } else {
        ElMessage.error(`报告生成失败：${t.errorContext || '未知原因'}`)
      }
      await load()
    }
  } catch (e) {
    stopPolling()
    generating.value = false
    ElMessage.error(e instanceof Error ? e.message : '进度查询失败')
  }
}

async function submit(): Promise<void> {
  if (!form.reportName.trim()) {
    ElMessage.warning('请填写报告名称')
    return
  }
  generating.value = true
  progress.value = 0
  try {
    const res = await generateReport({
      reportName: form.reportName.trim(),
      reportType: form.reportType,
      period: form.period,
      summary: form.summary.trim() || undefined
    })
    taskId.value = res.taskId
    dialogVisible.value = false
    stopPolling()
    timer = setInterval(() => pollTask(res.taskId), 1500)
    await pollTask(res.taskId)
  } catch (e) {
    generating.value = false
    ElMessage.error(e instanceof Error ? e.message : '提交失败')
  }
}

async function download(row: ReportRecord, format: ReportFormat): Promise<void> {
  const key = `${row.id}-${format}`
  downloading.value = key
  try {
    const blob = await downloadReport(row.id, format)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${row.reportName}.${format === 'WORD' ? 'docx' : format === 'EXCEL' ? 'xlsx' : 'pdf'}`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success(`${formatLabel(format)} 已下载`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '下载失败')
  } finally {
    downloading.value = null
  }
}

onMounted(load)
onBeforeUnmount(stopPolling)
</script>

<template>
  <div class="page">
    <PageHeader title="报告与成果"
                subtitle="年度人才需求与专业建设分析报告的生成、归档与多格式导出，内容全部来自已入库统计数据">
      <template #actions>
        <el-button @click="load"><AppIcon name="refresh" :size="14" style="margin-right: 4px" />刷新</el-button>
        <el-button v-if="can('REPORT_COMPILE')" type="primary" @click="dialogVisible = true">
          <AppIcon name="report" :size="14" style="margin-right: 4px" />生成报告
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="`加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <el-alert v-if="taskId !== null && generating" type="info" :closable="false" class="alert">
      <div class="progress-row">
        <span>报告生成中（任务 #{{ taskId }}）</span>
        <el-progress :percentage="progress" :stroke-width="8" style="flex: 1" />
      </div>
    </el-alert>

    <div class="kpi-grid">
      <StatCard label="报告总数" :value="reports.length" unit="份" icon="report" tone="blue" :loading="loading"
                note="按生成时间倒序" />
      <StatCard label="已生成" :value="doneCount" unit="份" icon="check" tone="green" :loading="loading"
                note="可下载 Word / Excel / PDF" />
      <StatCard label="失败 / 生成中" :value="reports.length - doneCount" unit="份" icon="warn" tone="orange"
                :loading="loading" note="失败原因逐条记录" />
      <StatCard label="覆盖周期" :value="periods.length" unit="个" icon="clock" tone="violet" :loading="loading"
                :note="periods.length ? periods.join('、') : '尚无归档周期'" />
    </div>

    <SectionCard v-if="latest" class="row featured"
                 :title="latest.reportName"
                 :subtitle="`${latest.reportType ?? '—'} · 周期 ${latest.period ?? '—'} · 生成于 ${latest.generatedAt ?? '—'}`">
      <template #actions>
        <el-tag size="small" :type="STATUS_META[latest.status]?.type ?? 'info'">
          {{ STATUS_META[latest.status]?.text ?? latest.status }}
        </el-tag>
      </template>

      <div class="featured-body">
        <div class="featured-main">
          <p class="featured-desc">
            汇总已入库的岗位需求、技能结构、专业调整建议与课程体系更新情况，
            数据口径与「产业数据库概览」「岗位需求与技能分析」一致，可逐项追溯到来源批次。
          </p>
          <div class="featured-meta">
            <span>来源链路：{{ latest.sourceRef || '未记录' }}</span>
            <span>生成人：{{ latest.generatedBy ?? '—' }}</span>
          </div>
          <div v-if="latest.failMessage" class="fail">{{ latest.failMessage }}</div>
        </div>
        <div class="featured-actions">
          <template v-if="formatsOf(latest).length && can('RESOURCE_DOWNLOAD')">
            <el-button v-for="f in formatsOf(latest)" :key="f" type="primary" plain size="small"
                       :loading="downloading === `${latest.id}-${f}`" @click="download(latest, f)">
              <AppIcon name="download" :size="13" style="margin-right: 4px" />{{ formatLabel(f) }}
            </el-button>
          </template>
          <span v-else class="muted">{{ formatsOf(latest).length ? '当前角色无下载权限' : '暂无可下载文件' }}</span>
        </div>
      </div>
    </SectionCard>

    <SectionCard title="报告归档" :subtitle="`共 ${reports.length} 份 · 三格式导出记录`" :padded="false" class="row">
      <el-table :data="reports" size="small" v-loading="loading">
        <el-table-column prop="id" label="#" width="60" />
        <el-table-column prop="reportName" label="报告名称" min-width="280" show-overflow-tooltip />
        <el-table-column prop="reportType" label="类型" width="100" />
        <el-table-column prop="period" label="周期" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="STATUS_META[row.status]?.type ?? 'info'">
              {{ STATUS_META[row.status]?.text ?? row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="generatedAt" label="生成时间" width="170" />
        <el-table-column label="下载" min-width="220">
          <template #default="{ row }">
            <template v-if="formatsOf(row).length && can('RESOURCE_DOWNLOAD')">
              <el-button v-for="f in formatsOf(row)" :key="f" link type="primary" size="small"
                         :loading="downloading === `${row.id}-${f}`" @click="download(row, f)">
                {{ formatLabel(f) }}
              </el-button>
            </template>
            <span v-else class="muted">{{ formatsOf(row).length ? '无下载权限' : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="failMessage" label="失败原因" min-width="160" show-overflow-tooltip />
        <template #empty><el-empty description="暂无报告：点击右上「生成报告」创建第一份" :image-size="60" /></template>
      </el-table>
    </SectionCard>

    <el-dialog v-model="dialogVisible" title="生成分析报告" width="520px">
      <el-form label-width="82px">
        <el-form-item label="报告名称"><el-input v-model="form.reportName" /></el-form-item>
        <el-form-item label="报告类型">
          <el-select v-model="form.reportType" style="width: 100%">
            <el-option value="ANNUAL" label="年度报告" />
            <el-option value="QUARTERLY" label="季度报告" />
            <el-option value="SPECIAL" label="专题报告" />
          </el-select>
        </el-form-item>
        <el-form-item label="报告周期"><el-input v-model="form.period" placeholder="如 2026" /></el-form-item>
        <el-form-item label="摘要说明">
          <el-input v-model="form.summary" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <p class="dialog-hint">生成过程为异步任务，完成后可在列表中按 Word / Excel / PDF 下载。</p>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="generating" @click="submit">开始生成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.progress-alert :deep(.el-alert__content) { width: 100%; }
.progress-row { display: flex; align-items: center; gap: 14px; font-size: 12.5px; }
.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.row { margin-top: 14px; }

.featured { border-left: 3px solid var(--brand); }
.featured-body { display: flex; justify-content: space-between; gap: 20px; align-items: flex-start; }
.featured-main { min-width: 0; }
.featured-desc { font-size: 12.5px; color: var(--text-2); line-height: 1.8; margin: 0 0 8px; max-width: 720px; }
.featured-meta { display: flex; gap: 18px; flex-wrap: wrap; font-size: 11.5px; color: var(--text-3); }
.fail { margin-top: 8px; font-size: 11.5px; color: var(--red); }
.featured-actions { display: flex; flex-direction: column; gap: 8px; flex-shrink: 0; }
.dialog-hint { font-size: 11.5px; color: var(--text-3); margin: 0 0 4px 82px; }
</style>
