<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  generateReport, queryReports, downloadReport,
  type ReportRecord, type ReportFormat, type SubmitResult
} from '@/api/report'
import { getTask, type TaskView } from '@/api/prediction'

/**
 * M5 报告中心页面（REQ-16 / AC-22 / T-045~T049）。
 * - 生成报告：填写名称/周期/摘要/来源链路，触发异步任务；
 * - 进度轮询：taskId 经 GET /tasks/{id} 轮询，完成/失败显式结束；
 * - 三格式下载：Word/Excel/PDF 按 report.fileUrls 可用性展示；
 * - 三态：加载 v-loading / 空 el-empty / 错误 el-alert，失败原因显式不伪造。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const reports = ref<ReportRecord[]>([])

const form = ref({
  reportName: '高校产业人才需求年度报告',
  reportType: 'ANNUAL',
  period: String(new Date().getFullYear()),
  summary: '汇总本年度产业人才需求与专业调整建议。',
  sources: '公开招聘平台、企业官网'
})
const generating = ref(false)
const progress = ref<SubmitResult | null>(null)
const taskState = ref<TaskView | null>(null)
let timer: ReturnType<typeof setInterval> | null = null

async function load() {
  loading.value = true
  error.value = null
  try {
    reports.value = await queryReports()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '报告列表加载失败'
    reports.value = []
  } finally {
    loading.value = false
  }
}

function stopPolling() {
  if (timer) { clearInterval(timer); timer = null }
}

async function pollTask(taskId: number) {
  try {
    const t = await getTask(taskId)
    taskState.value = t
    if (t.status === 'DONE' || t.status === 'FAILED' || t.status === 'DEAD_LETTER') {
      stopPolling()
      if (t.status === 'DONE') {
        ElMessage.success('报告生成完成')
      } else {
        ElMessage.error(`报告生成失败：${t.errorContext || '未知原因'}`)
      }
      await load()
    }
  } catch (e) {
    stopPolling()
    error.value = e instanceof Error ? e.message : '任务进度查询失败'
  }
}

async function submit() {
  if (!form.value.reportName.trim()) {
    ElMessage.warning('请填写报告名称')
    return
  }
  generating.value = true
  error.value = null
  taskState.value = null
  try {
    const sources = form.value.sources.split(/[、,，]/).map(s => s.trim()).filter(Boolean)
    const result = await generateReport({
      reportName: form.value.reportName.trim(),
      reportType: form.value.reportType || undefined,
      period: form.value.period || undefined,
      summary: form.value.summary || undefined,
      sourceRefs: sources,
      generatedBy: 1
    })
    progress.value = result
    ElMessage.success('报告生成任务已提交')
    stopPolling()
    timer = setInterval(() => pollTask(result.taskId), 1500)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '报告生成失败'
  } finally {
    generating.value = false
  }
}

async function download(r: ReportRecord, format: ReportFormat) {
  if (r.status !== 'DONE' || !r.fileUrls || !r.fileUrls[format]) {
    ElMessage.warning('该格式尚未生成，无法下载')
    return
  }
  try {
    const blob = await downloadReport(r.id, format)
    if (blob.size === 0) throw new Error('下载文件为空')
    const ext = format === 'WORD' ? 'docx' : format === 'EXCEL' ? 'xlsx' : 'pdf'
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${r.reportName}.${ext}`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '下载失败')
  }
}

onMounted(load)
onUnmounted(stopPolling)
</script>

<template>
  <div class="report-page" v-loading="loading">
    <el-alert v-if="error" type="error" :title="error" show-icon class="mb" />

    <el-card class="mb">
      <template #header><span>生成分析报告</span></template>
      <el-form :model="form" label-width="110px">
        <el-form-item label="报告名称">
          <el-input v-model="form.reportName" placeholder="如：高校产业人才需求年度报告" />
        </el-form-item>
        <el-form-item label="报告周期">
          <el-input v-model="form.period" placeholder="如：2026" />
        </el-form-item>
        <el-form-item label="报告摘要">
          <el-input v-model="form.summary" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="数据来源">
          <el-input v-model="form.sources" placeholder="多个来源用顿号或逗号分隔（INV-11 来源链路）" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="generating" @click="submit">生成报告</el-button>
        </el-form-item>
      </el-form>

      <el-alert v-if="progress" type="info" show-icon class="mb"
        :title="`任务 ${progress.taskId}：${taskState?.status || 'PENDING'} ${taskState?.progress ?? 0}%`" />
      <el-progress v-if="taskState && taskState.status !== 'DONE' && taskState.status !== 'FAILED'"
        :percentage="taskState.progress" />
    </el-card>

    <el-card>
      <template #header><span>报告列表（Word / Excel / PDF 三格式）</span></template>
      <el-empty v-if="!reports.length" description="暂无报告，请先生成" />
      <el-table v-else :data="reports" border stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="reportName" label="报告名称" min-width="180" />
        <el-table-column prop="period" label="周期" width="90" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'DONE' ? 'success' : row.status === 'FAILED' ? 'danger' : 'warning'">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="来源链路（INV-11）" min-width="180">
          <template #default="{ row }">{{ row.sourceRef || '未提供' }}</template>
        </el-table-column>
        <el-table-column label="下载" width="250">
          <template #default="{ row }">
            <template v-if="row.status === 'DONE'">
              <el-button size="small" :disabled="!row.fileUrls?.WORD" @click="download(row, 'WORD')">Word</el-button>
              <el-button size="small" :disabled="!row.fileUrls?.EXCEL" @click="download(row, 'EXCEL')">Excel</el-button>
              <el-button size="small" :disabled="!row.fileUrls?.PDF" @click="download(row, 'PDF')">PDF</el-button>
            </template>
            <span v-else class="fail-text">{{ row.failMessage || '生成中…' }}</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.report-page { padding: 8px; }
.mb { margin-bottom: 16px; }
.fail-text { color: #d93025; font-size: 12px; }
</style>
