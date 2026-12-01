<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  queryCourses, queryKnowledgePoints, queryProjectCases, queryDeliveryCheck,
  submitCourseUpdate, approveCourseUpdate, queryCourseUpdates,
  queryAdjustments, queryAnnualCheck, confirmAdjustment, generateAnnualReport,
  type Course, type KnowledgePoint, type ProjectCaseCoverage, type DeliveryCheck,
  type CourseUpdate, type Adjustment, type AnnualCheck, type AnnualReport
} from '@/api/curriculum'

/**
 * T-044 课程与调整页面（REQ-12~15 / AC-17~21）。
 * 四个区块：课程资源浏览/下载、知识技能点、项目案例、课程更新建议、年度调整建议。
 * 三态显式：加载态 v-loading、空态 el-empty、错误态 el-alert，缺口显式标注（不视为达标）。
 */
const loading = ref(false)
const error = ref<string | null>(null)

const courses = ref<Course[]>([])
const points = ref<KnowledgePoint[]>([])
const cases = ref<ProjectCaseCoverage | null>(null)
const delivery = ref<DeliveryCheck | null>(null)
const updates = ref<CourseUpdate[]>([])
const adjustments = ref<Adjustment[]>([])
const annualCheck = ref<AnnualCheck | null>(null)
const report = ref<AnnualReport | null>(null)

const currentYear = new Date().getFullYear()
const year = ref(currentYear)

// 更新建议提交表单（教师提交，INV-10 未审批不生效）
const submitForm = ref({ courseId: 0, proposerId: 1, proposal: '' })
const submitting = ref(false)

async function load() {
  loading.value = true
  error.value = null
  try {
    const [c, kp, pc, dc, cu, adj, ac] = await Promise.all([
      queryCourses(), queryKnowledgePoints(), queryProjectCases(), queryDeliveryCheck(),
      queryCourseUpdates(), queryAdjustments(year.value), queryAnnualCheck(year.value)
    ])
    courses.value = c
    points.value = kp
    cases.value = pc
    delivery.value = dc
    updates.value = cu
    adjustments.value = adj
    annualCheck.value = ac
    report.value = null
  } catch (e) {
    error.value = e instanceof Error ? e.message : '未知错误'
    courses.value = []; points.value = []; cases.value = null; delivery.value = null
    updates.value = []; adjustments.value = []; annualCheck.value = null
  } finally {
    loading.value = false
  }
}

async function submitUpdate() {
  if (!submitForm.value.courseId || !submitForm.value.proposal.trim()) {
    ElMessage.warning('请选择课程并填写建议内容')
    return
  }
  submitting.value = true
  try {
    await submitCourseUpdate({
      courseId: submitForm.value.courseId,
      proposerId: submitForm.value.proposerId,
      proposal: submitForm.value.proposal.trim()
    })
    ElMessage.success('建议已提交，待专业负责人审批后生效（INV-10）')
    submitForm.value.proposal = ''
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '提交失败')
  } finally {
    submitting.value = false
  }
}

async function approveUpdate(row: CourseUpdate) {
  try {
    await approveCourseUpdate(row.id, 20)
    ElMessage.success('审批通过，课程更新已生效')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '审批失败')
  }
}

async function confirmAdvice(row: Adjustment) {
  try {
    await confirmAdjustment(row.id, 20)
    ElMessage.success('建议已确认')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '确认失败')
  }
}

async function generateReport() {
  try {
    report.value = await generateAnnualReport(year.value)
    if (report.value.qualified) {
      ElMessage.success('年度报告已归档，来源链路可追溯')
    } else {
      ElMessage.warning('报告已归档，但存在缺口，未标记为达标')
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '报告生成失败')
  }
}

function downloadResource(url: string | null) {
  if (!url) {
    ElMessage.warning('该案例暂无可下载资源')
    return
  }
  window.open(url, '_blank')
}

onMounted(load)
</script>

<template>
  <div class="curriculum-page" v-loading="loading">
    <div class="page-header">
      <h2>课程体系与专业调整</h2>
      <el-button type="primary" size="small" @click="load">刷新</el-button>
    </div>

    <el-alert v-if="error" :title="error" type="error" show-icon class="mb" />

    <!-- 交付检查：AC-17/18/19 缺口显式 -->
    <el-card class="mb" shadow="never">
      <template #header>
        <div class="card-header">
          <span>交付检查（课程体系 / 技能点 / 项目案例）</span>
          <el-tag v-if="delivery" :type="delivery.passed ? 'success' : 'danger'" size="small">
            {{ delivery.passed ? '达标' : '存在缺口' }}
          </el-tag>
        </div>
      </template>
      <template v-if="delivery">
        <el-alert v-if="!delivery.passed" type="warning" show-icon :closable="false"
                  title="交付物存在缺口，未视为达标">
          <ul class="issue-list">
            <li v-for="(issue, i) in delivery.issues" :key="i">{{ issue }}</li>
          </ul>
        </el-alert>
        <el-empty v-else description="课程体系、技能点映射与项目案例覆盖均达标" :image-size="60" />
      </template>
      <el-skeleton v-else :rows="2" animated />
    </el-card>

    <!-- 课程体系 + 知识技能点 -->
    <el-row :gutter="16" class="mb">
      <el-col :span="12">
        <el-card shadow="never">
          <template #header>
            <span>AI 协同课程体系（{{ courses.length }} 套）</span>
          </template>
          <el-table :data="courses" size="small" v-if="courses.length">
            <el-table-column prop="courseName" label="课程名称" />
            <el-table-column prop="courseType" label="类别" width="100" />
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="暂无课程体系（INV-05 需至少 1 套）" :image-size="60" />
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <template #header>
            <span>知识技能点（{{ points.length }}）</span>
          </template>
          <el-table :data="points" size="small" v-if="points.length">
            <el-table-column prop="pointName" label="技能点" />
            <el-table-column prop="mappingStatus" label="映射状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.mappingStatus === 'MAPPED' ? 'success' : 'warning'" size="small">
                  {{ row.mappingStatus }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="说明" min-width="140">
              <template #default="{ row }">
                <span class="muted">{{ row.mappingNote || '已关联技能分析结果' }}</span>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="暂无知识技能点" :image-size="60" />
        </el-card>
      </el-col>
    </el-row>

    <!-- 项目案例：覆盖情况 + 下载 -->
    <el-card class="mb" shadow="never">
      <template #header>
        <div class="card-header">
          <span>项目案例 / 实践资源</span>
          <el-tag v-if="cases" :type="cases.fullCoverage ? 'success' : 'warning'" size="small">
            {{ cases.fullCoverage ? '覆盖全环节' : '缺环节：' + cases.missingPhases.join('、') }}
          </el-tag>
        </div>
      </template>
      <el-table :data="cases?.cases || []" size="small" v-if="cases && cases.cases.length">
        <el-table-column prop="caseName" label="案例名称" />
        <el-table-column prop="phase" label="软件工程环节" width="120" />
        <el-table-column prop="description" label="描述" min-width="160" />
        <el-table-column label="资源" width="100">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="downloadResource(row.resourceUrl)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="暂无项目案例" :image-size="60" />
    </el-card>

    <!-- 课程更新建议：教师提交 + 审批 -->
    <el-row :gutter="16" class="mb">
      <el-col :span="10">
        <el-card shadow="never">
          <template #header><span>提交课程更新建议（教师）</span></template>
          <el-form :model="submitForm" label-width="90px" size="small">
            <el-form-item label="课程">
              <el-select v-model="submitForm.courseId" placeholder="选择课程" style="width:100%">
                <el-option v-for="c in courses.filter(x => x.status === 'ACTIVE')" :key="c.id"
                           :label="c.courseName" :value="c.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="教师ID">
              <el-input-number v-model="submitForm.proposerId" :min="1" :max="999999" />
            </el-form-item>
            <el-form-item label="建议内容">
              <el-input v-model="submitForm.proposal" type="textarea" :rows="3"
                        placeholder="例如：新增大模型应用模块" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="submitting" @click="submitUpdate">提交建议</el-button>
            </el-form-item>
          </el-form>
          <p class="muted tip">提交后状态为 PENDING，须经专业负责人审批方可生效（INV-10）。</p>
        </el-card>
      </el-col>
      <el-col :span="14">
        <el-card shadow="never">
          <template #header><span>更新建议列表（{{ updates.length }}）</span></template>
          <el-table :data="updates" size="small" v-if="updates.length">
            <el-table-column prop="proposal" label="建议内容" min-width="160" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'APPROVED' ? 'success' : row.status === 'REJECTED' ? 'info' : 'warning'" size="small">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90">
              <template #default="{ row }">
                <el-button v-if="row.status === 'PENDING'" link type="primary" size="small"
                           @click="approveUpdate(row)">审批通过</el-button>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="暂无更新建议" :image-size="60" />
        </el-card>
      </el-col>
    </el-row>

    <!-- 年度调整建议：缺口显式 + 确认 + 报告归档 -->
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>年度专业调整建议（{{ year }}）</span>
          <div>
            <el-input-number v-model="year" :min="2020" :max="2100" size="small" controls-position="right" />
            <el-button size="small" style="margin-left:8px" @click="load">查询</el-button>
            <el-button type="primary" size="small" style="margin-left:8px" @click="generateReport">生成年度报告</el-button>
          </div>
        </div>
      </template>

      <el-alert v-if="annualCheck && !annualCheck.passed" type="warning" show-icon :closable="false"
                class="mb" :title="annualCheck.message" />
      <el-alert v-else-if="annualCheck" type="success" show-icon :closable="false" class="mb"
                :title="annualCheck.message" />

      <el-table :data="adjustments" size="small" v-if="adjustments.length">
        <el-table-column prop="suggestion" label="调整建议" min-width="180" />
        <el-table-column label="配套项目清单" min-width="180">
          <template #default="{ row }">
            <el-tag v-for="p in row.projectList" :key="p" size="small" class="mr">{{ p }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'CONFIRMED' ? 'success' : 'info'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'CONFIRMED'" link type="primary" size="small"
                       @click="confirmAdvice(row)">确认</el-button>
            <span v-else class="muted">已确认</span>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="本年度暂无调整建议" :image-size="60" />

      <div v-if="report" class="report-box">
        <h4>年度报告归档（来源链路可追溯 · AC-22）</h4>
        <p>归档编号：{{ report.id }} ｜ 建议数：{{ report.adviceCount }} ｜
          <el-tag :type="report.qualified ? 'success' : 'warning'" size="small">
            {{ report.qualified ? '达标' : '存在缺口' }}
          </el-tag>
        </p>
        <p v-if="report.gapMessage" class="muted">{{ report.gapMessage }}</p>
        <p class="muted">来源链路：
          <el-tag v-for="s in report.sourceRefs" :key="s" size="small" class="mr">{{ s }}</el-tag>
          <span v-if="!report.sourceRefs.length">无</span>
        </p>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.curriculum-page { padding: 4px; }
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.page-header h2 { margin: 0; font-size: 18px; }
.card-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.mb { margin-bottom: 16px; }
.mr { margin-right: 6px; }
.muted { color: #909399; font-size: 12px; }
.tip { margin-top: 8px; }
.issue-list { margin: 4px 0 0 16px; padding: 0; font-size: 12px; }
.report-box { margin-top: 16px; padding: 12px; background: #f5f7fa; border-radius: 4px; }
.report-box h4 { margin: 0 0 8px; font-size: 14px; }
.report-box p { margin: 4px 0; }
</style>
