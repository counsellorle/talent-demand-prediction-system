<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { ElMessageBox } from 'element-plus/es/components/message-box/index.mjs'
import {
  queryCourses, queryKnowledgePoints, queryProjectCases, queryDeliveryCheck,
  createCourse, createKnowledgePoint, mapKnowledgePoints,
  queryCourseUpdates, submitCourseUpdate, approveCourseUpdate,
  type Course, type KnowledgePoint, type ProjectCaseCoverage, type DeliveryCheck,
  type CourseUpdate, type MappingReport
} from '@/api/curriculum'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import { can } from '@/utils/perm'
import SectionCard from '@/components/SectionCard.vue'
import AppIcon from '@/components/AppIcon.vue'

/**
 * 课程体系与知识点（原型 5）。
 * 三块联动：课程列表 → 该课程知识点 → 与技能标签的映射状态；
 * 映射结果未命中时保持 UNMAPPED 并写明原因（AC-18 不用空映射冒充已关联）。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const courses = ref<Course[]>([])
const points = ref<KnowledgePoint[]>([])
const coverage = ref<ProjectCaseCoverage | null>(null)
const delivery = ref<DeliveryCheck | null>(null)
const updates = ref<CourseUpdate[]>([])

const selectedCourseId = ref<number | null>(null)
const keyword = ref('')
const mappingReport = ref<MappingReport | null>(null)
const mapping = ref(false)

const courseDialog = ref(false)
const courseForm = reactive({ courseName: '', courseType: '专业核心', description: '' })
const savingCourse = ref(false)

const pointDialog = ref(false)
const pointForm = reactive({ pointName: '', courseId: null as number | null })
const savingPoint = ref(false)

const updateDialog = ref(false)
const updateForm = reactive({ courseId: null as number | null, proposerId: 1, proposal: '' })
const savingUpdate = ref(false)
const approvingId = ref<number | null>(null)

const mappedCount = computed(() => points.value.filter(p => p.mappingStatus === 'MAPPED').length)
const unmappedCount = computed(() => points.value.length - mappedCount.value)
const selectedCourse = computed(() => courses.value.find(c => c.id === selectedCourseId.value) ?? null)

const pointsOfCourse = computed(() => {
  const base = selectedCourseId.value === null
    ? points.value
    : points.value.filter(p => p.courseId === selectedCourseId.value)
  const k = keyword.value.trim()
  return k ? base.filter(p => p.pointName.includes(k)) : base
})

function countOf(courseId: number): number {
  return points.value.filter(p => p.courseId === courseId).length
}
function mappedOf(courseId: number): number {
  return points.value.filter(p => p.courseId === courseId && p.mappingStatus === 'MAPPED').length
}
function courseName(courseId: number): string {
  return courses.value.find(c => c.id === courseId)?.courseName ?? `#${courseId}`
}

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    const [cs, ps, cov, chk, ups] = await Promise.all([
      queryCourses(), queryKnowledgePoints(), queryProjectCases(), queryDeliveryCheck(), queryCourseUpdates()
    ])
    courses.value = cs
    points.value = ps
    coverage.value = cov
    delivery.value = chk
    updates.value = ups
    if (selectedCourseId.value === null && cs.length) selectedCourseId.value = cs[0].id
  } catch (e) {
    error.value = e instanceof Error ? e.message : '课程数据加载失败'
  } finally {
    loading.value = false
  }
}

async function doMapping(): Promise<void> {
  mapping.value = true
  try {
    const report = await mapKnowledgePoints()
    mappingReport.value = report
    ElMessage.success(`对齐完成：命中 ${report.mappedCount} 项，未命中 ${report.unmappedCount} 项`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '对齐失败')
  } finally {
    mapping.value = false
  }
}

async function saveCourse(): Promise<void> {
  if (!courseForm.courseName.trim()) {
    ElMessage.warning('请填写课程名称')
    return
  }
  savingCourse.value = true
  try {
    const created = await createCourse({
      courseName: courseForm.courseName.trim(),
      courseType: courseForm.courseType,
      description: courseForm.description.trim() || undefined
    })
    ElMessage.success('课程已创建')
    courseDialog.value = false
    courseForm.courseName = ''
    courseForm.description = ''
    await load()
    selectedCourseId.value = created.id
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '创建失败')
  } finally {
    savingCourse.value = false
  }
}

async function savePoint(): Promise<void> {
  if (!pointForm.pointName.trim() || !pointForm.courseId) {
    ElMessage.warning('请填写知识点名称并选择课程')
    return
  }
  savingPoint.value = true
  try {
    await createKnowledgePoint(pointForm.pointName.trim(), pointForm.courseId)
    ElMessage.success('知识点已创建，状态为 UNMAPPED，请执行「对齐映射」')
    pointDialog.value = false
    pointForm.pointName = ''
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '创建失败')
  } finally {
    savingPoint.value = false
  }
}

function openUpdate(): void {
  updateForm.courseId = selectedCourseId.value
  updateForm.proposal = ''
  updateDialog.value = true
}

async function saveUpdate(): Promise<void> {
  if (!updateForm.courseId || !updateForm.proposal.trim()) {
    ElMessage.warning('请选择课程并填写更新建议')
    return
  }
  savingUpdate.value = true
  try {
    await submitCourseUpdate({
      courseId: updateForm.courseId,
      proposerId: updateForm.proposerId,
      proposal: updateForm.proposal.trim()
    })
    ElMessage.success('建议已提交，待专业负责人审批后生效（INV-10）')
    updateDialog.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '提交失败')
  } finally {
    savingUpdate.value = false
  }
}

async function approve(row: CourseUpdate): Promise<void> {
  let approverId: number
  try {
    const res = await ElMessageBox.prompt('请输入审批人工号（专业负责人）', '审批课程更新建议', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      inputPattern: /^\d+$/,
      inputErrorMessage: '请输入数字工号'
    })
    approverId = Number(res.value)
  } catch {
    return
  }
  approvingId.value = row.id
  try {
    await approveCourseUpdate(row.id, approverId)
    ElMessage.success('已审批通过')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '审批失败')
  } finally {
    approvingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader title="课程体系与知识点"
                subtitle="课程—知识点—技能标签三级联动；映射状态实时判定，未命中不冒充已关联">
      <template #actions>
        <el-button v-if="can('COURSE_UPDATE_APPROVE')" @click="courseDialog = true"><AppIcon name="plus" :size="14" style="margin-right: 4px" />新增课程</el-button>
        <el-button v-if="can('COURSE_UPDATE_APPROVE')" @click="pointDialog = true"><AppIcon name="plus" :size="14" style="margin-right: 4px" />新增知识点</el-button>
        <el-button v-if="can('COURSE_UPDATE_APPROVE')" type="primary" :loading="mapping" @click="doMapping">
          <AppIcon name="link" :size="14" style="margin-right: 4px" />对齐映射
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="`加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <el-alert v-if="mappingReport" class="alert" type="success" show-icon
              :closable="true" @close="mappingReport = null"
              :title="`对齐结果：命中 ${mappingReport.mappedCount}/${mappingReport.totalCount} 项，未命中 ${mappingReport.unmappedCount} 项`"
              :description="`技能标签库 ${mappingReport.tagLibrarySize} 个标签，采集技能证据 ${mappingReport.evidenceTotal} 条；未命中的知识点保持 UNMAPPED 并记录原因`" />

    <div class="kpi-grid">
      <StatCard label="课程数" :value="courses.length" unit="门" icon="book" tone="blue" :loading="loading"
                note="覆盖专业基础 / 核心 / 拓展" />
      <StatCard label="知识点总数" :value="points.length" unit="个" icon="overview" tone="violet" :loading="loading" />
      <StatCard label="已映射技能" :value="mappedCount" unit="个" icon="link" tone="green" :loading="loading"
                :note="`未映射 ${unmappedCount} 个（需补齐或对齐）`" />
      <StatCard label="项目案例覆盖" :value="coverage ? coverage.coveredPhases.length : null" unit="个环节"
                icon="target" tone="orange" :loading="loading"
                :note="coverage?.missingPhases.length ? `缺口环节：${coverage.missingPhases.join('、')}` : '六个工程环节已覆盖'" />
    </div>

    <el-row :gutter="14" class="row">
      <el-col :xs="24" :sm="10" :lg="7">
        <SectionCard title="课程列表" :subtitle="`共 ${courses.length} 门 · 点击查看知识点`" :padded="false">
          <div class="course-list">
            <button type="button" class="course-item" :class="{ active: selectedCourseId === null }"
                    @click="selectedCourseId = null">
              <div class="course-main">
                <span class="course-name">全部课程</span>
                <span class="course-meta">含所有知识点</span>
              </div>
              <span class="course-count">{{ points.length }}</span>
            </button>
            <button v-for="c in courses" :key="c.id" type="button" class="course-item"
                    :class="{ active: selectedCourseId === c.id }" @click="selectedCourseId = c.id">
              <div class="course-main">
                <span class="course-name">{{ c.courseName }}</span>
                <span class="course-meta">{{ c.courseType || '未分类' }} · 已映射 {{ mappedOf(c.id) }}</span>
              </div>
              <span class="course-count">{{ countOf(c.id) }}</span>
            </button>
            <el-empty v-if="!courses.length && !loading" description="暂无课程" :image-size="56" />
          </div>
        </SectionCard>
      </el-col>

      <el-col :xs="24" :sm="14" :lg="17">
        <SectionCard :title="selectedCourse ? selectedCourse.courseName : '全部知识点'"
                     :subtitle="selectedCourse?.description || '按映射状态与名称筛选'">
          <template #actions>
            <el-input v-model="keyword" size="small" placeholder="搜索知识点" clearable style="width: 160px" />
          </template>

          <div v-if="delivery && !delivery.passed" class="gap-bar">
            <AppIcon name="warn" :size="14" />
            <span>交付检查未通过：{{ delivery.issues.join('；') }}</span>
          </div>
          <div v-else-if="delivery?.passed" class="ok-bar">
            <AppIcon name="check" :size="14" /><span>交付检查通过：课程、知识点映射与项目案例覆盖均满足要求</span>
          </div>

          <el-table :data="pointsOfCourse" size="small" v-loading="loading" style="width: 100%">
            <el-table-column prop="pointName" label="知识点" min-width="190" show-overflow-tooltip />
            <el-table-column label="所属课程" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">{{ courseName(row.courseId) }}</template>
            </el-table-column>
            <el-table-column label="映射状态" width="104">
              <template #default="{ row }">
                <el-tag size="small" :type="row.mappingStatus === 'MAPPED' ? 'success' : 'warning'" effect="light">
                  {{ row.mappingStatus === 'MAPPED' ? '已映射' : '未映射' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="tagId" label="技能标签" width="96">
              <template #default="{ row }">
                <span v-if="row.tagId" class="mono">#{{ row.tagId }}</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="说明" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">
                <span :class="row.mappingStatus === 'MAPPED' ? 'muted' : 'warn-text'">
                  {{ row.mappingNote || (row.mappingStatus === 'MAPPED' ? '已关联技能分析结果' : '尚未对齐技能标签') }}
                </span>
              </template>
            </el-table-column>
            <template #empty><el-empty description="该课程暂无知识点" :image-size="60" /></template>
          </el-table>
        </SectionCard>
      </el-col>
    </el-row>

    <el-row :gutter="14" class="row">
      <el-col :xs="24" :sm="12" :lg="12">
        <SectionCard title="课程更新建议" :subtitle="`待审批 ${updates.filter(u => u.status === 'PENDING').length} 条 · 审批后生效（INV-10）`">
          <template #actions>
            <el-button v-if="can('COURSE_UPDATE_SUBMIT')" link type="primary" size="small" @click="openUpdate">提交建议</el-button>
          </template>
          <div v-if="updates.length" class="update-list">
            <div v-for="u in updates" :key="u.id" class="update-item">
              <div class="update-main">
                <span class="update-course">{{ courseName(u.courseId) }}</span>
                <p class="update-text">{{ u.proposal }}</p>
                <span class="muted">提交人工号 {{ u.proposerId }}</span>
              </div>
              <div class="update-side">
                <el-tag size="small" :type="u.status === 'APPROVED' ? 'success' : u.status === 'REJECTED' ? 'danger' : 'info'">
                  {{ u.status === 'APPROVED' ? '已通过' : u.status === 'REJECTED' ? '已驳回' : '待审批' }}
                </el-tag>
                <el-button v-if="u.status === 'PENDING' && can('COURSE_UPDATE_APPROVE')" link type="primary" size="small"
                           :loading="approvingId === u.id" @click="approve(u)">审批</el-button>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无课程更新建议" :image-size="60" />
        </SectionCard>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="12">
        <SectionCard title="项目案例覆盖" :subtitle="coverage?.fullCoverage ? '六个工程环节全覆盖' : '缺口环节需补充案例'">
          <div class="phase-grid">
            <div v-for="phase in ['需求', '设计', '编码', '测试', '部署', '运维']" :key="phase" class="phase"
                 :class="{ missing: coverage?.missingPhases.includes(phase) }">
              <AppIcon :name="coverage?.missingPhases.includes(phase) ? 'warn' : 'check'" :size="13" />
              <span>{{ phase }}</span>
            </div>
          </div>
          <el-table :data="coverage?.cases ?? []" size="small" style="margin-top: 12px">
            <el-table-column prop="caseName" label="案例" min-width="180" show-overflow-tooltip />
            <el-table-column prop="phase" label="环节" width="90" />
            <template #empty><el-empty description="暂无项目案例" :image-size="56" /></template>
          </el-table>
        </SectionCard>
      </el-col>
    </el-row>

    <el-dialog v-model="courseDialog" title="新增课程" width="440px">
      <el-form label-width="76px">
        <el-form-item label="课程名称"><el-input v-model="courseForm.courseName" placeholder="如：分布式系统设计" /></el-form-item>
        <el-form-item label="课程类别">
          <el-select v-model="courseForm.courseType" style="width: 100%">
            <el-option value="专业基础" label="专业基础" />
            <el-option value="专业核心" label="专业核心" />
            <el-option value="专业拓展" label="专业拓展" />
          </el-select>
        </el-form-item>
        <el-form-item label="课程简介"><el-input v-model="courseForm.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="courseDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingCourse" @click="saveCourse">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pointDialog" title="新增知识点" width="440px">
      <el-form label-width="76px">
        <el-form-item label="所属课程">
          <el-select v-model="pointForm.courseId" style="width: 100%" placeholder="选择课程">
            <el-option v-for="c in courses" :key="c.id" :value="c.id" :label="c.courseName" />
          </el-select>
        </el-form-item>
        <el-form-item label="知识点"><el-input v-model="pointForm.pointName" placeholder="如：服务注册与发现" /></el-form-item>
      </el-form>
      <p class="dialog-hint">新建知识点状态为 UNMAPPED，需执行「对齐映射」才会关联技能标签。</p>
      <template #footer>
        <el-button @click="pointDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingPoint" @click="savePoint">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="updateDialog" title="提交课程更新建议" width="480px">
      <el-form label-width="86px">
        <el-form-item label="课程">
          <el-select v-model="updateForm.courseId" style="width: 100%" placeholder="选择课程">
            <el-option v-for="c in courses" :key="c.id" :value="c.id" :label="c.courseName" />
          </el-select>
        </el-form-item>
        <el-form-item label="提交人工号"><el-input-number v-model="updateForm.proposerId" :min="1" :controls="false" style="width: 100%" /></el-form-item>
        <el-form-item label="建议内容"><el-input v-model="updateForm.proposal" type="textarea" :rows="4" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="updateDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingUpdate" @click="saveUpdate">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.row { margin-top: 14px; }

.course-list { max-height: 480px; overflow-y: auto; padding: 6px; }
.course-item {
  width: 100%; display: flex; align-items: center; justify-content: space-between; gap: 10px;
  border: 1px solid transparent; background: transparent; border-radius: 8px;
  padding: 9px 10px; cursor: pointer; text-align: left; margin-bottom: 2px;
}
.course-item:hover { background: #f7faff; }
.course-item.active { background: var(--brand-050); border-color: #d5e3fb; }
.course-main { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.course-name { font-size: 12.5px; color: var(--text); font-weight: 500; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.course-meta { font-size: 10.5px; color: var(--text-3); }
.course-count {
  font-size: 11px; color: var(--text-2); background: #f1f4f9; border-radius: 10px;
  padding: 1px 7px; flex-shrink: 0;
}
.course-item.active .course-count { background: #fff; color: var(--brand); }

.gap-bar, .ok-bar {
  display: flex; align-items: flex-start; gap: 7px; font-size: 11.5px; line-height: 1.7;
  padding: 8px 10px; border-radius: 7px; margin-bottom: 12px;
}
.gap-bar { background: var(--orange-soft); color: #8a5a12; }
.ok-bar { background: var(--green-soft); color: #0b6b49; }
.warn-text { color: #a8701a; }

.update-list { display: flex; flex-direction: column; gap: 9px; max-height: 260px; overflow-y: auto; }
.update-item {
  display: flex; justify-content: space-between; gap: 12px; padding: 9px 10px;
  border: 1px solid var(--border); border-radius: 8px; background: #fcfdff;
}
.update-main { min-width: 0; }
.update-course { font-size: 12px; font-weight: 600; color: var(--text); }
.update-text { font-size: 11.5px; color: var(--text-2); margin: 4px 0; line-height: 1.6; }
.update-side { display: flex; flex-direction: column; align-items: flex-end; gap: 4px; flex-shrink: 0; }

.phase-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(120px, 1fr)); gap: 7px; }
.phase {
  display: flex; align-items: center; gap: 5px; font-size: 11.5px; color: #0b6b49;
  background: var(--green-soft); border-radius: 6px; padding: 6px 8px;
}
.phase.missing { color: #a8701a; background: var(--orange-soft); }
.dialog-hint { font-size: 11.5px; color: var(--text-3); margin: 0 0 4px 76px; }
</style>
