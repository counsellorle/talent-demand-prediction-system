<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { ElMessageBox } from 'element-plus/es/components/message-box/index.mjs'
import {
  queryAdjustments, queryAnnualCheck, confirmAdjustment, deriveAdjustments, generateAnnualReport,
  type Adjustment, type AnnualCheck, type AnnualReport
} from '@/api/curriculum'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import AppIcon from '@/components/AppIcon.vue'
import { can } from '@/utils/perm'

/**
 * 专业调整建议（原型 4）。
 * 建议不是人工填的：由"技能需求量 + 知识点覆盖情况"按确定性规则派生，
 * 每条都带数据依据与来源链路（INV-11）；确认后计入年度达标（INV-04：≥4 项）。
 */
const thisYear = new Date().getFullYear()
const year = ref(thisYear + 1)
const yearOptions = [thisYear + 1, thisYear, thisYear - 1]

const loading = ref(false)
const error = ref<string | null>(null)
const list = ref<Adjustment[]>([])
const check = ref<AnnualCheck | null>(null)
const deriving = ref(false)
const confirmingId = ref<number | null>(null)
const archiving = ref(false)
const activeType = ref<'ALL' | 'ADD' | 'MODIFY' | 'SUSPEND'>('ALL')

const TYPE_META: Record<string, { text: string; color: string; bg: string }> = {
  ADD: { text: '新增', color: '#1f5fd4', bg: '#eef4ff' },
  MODIFY: { text: '调整', color: '#0f9d68', bg: '#e7f7f0' },
  SUSPEND: { text: '暂停', color: '#d9534f', bg: '#fdeeee' }
}
const PRIORITY_META: Record<string, { text: string; color: string; bg: string }> = {
  HIGH: { text: '高优先级', color: '#d9534f', bg: '#fdeeee' },
  MEDIUM: { text: '中优先级', color: '#e08a1e', bg: '#fdf3e3' },
  LOW: { text: '低优先级', color: '#8494a9', bg: '#f2f5fa' }
}

const filtered = computed(() =>
  activeType.value === 'ALL' ? list.value : list.value.filter(a => (a.changeType ?? 'ADD') === activeType.value))

const confirmedCount = computed(() => list.value.filter(a => a.status === 'CONFIRMED').length)
const pendingCount = computed(() => list.value.length - confirmedCount.value)
const priorityCount = computed(() => ({
  HIGH: list.value.filter(a => a.priority === 'HIGH').length,
  MEDIUM: list.value.filter(a => a.priority === 'MEDIUM').length,
  LOW: list.value.filter(a => a.priority === 'LOW').length
}))
const typeCount = computed(() => ({
  ALL: list.value.length,
  ADD: list.value.filter(a => (a.changeType ?? 'ADD') === 'ADD').length,
  MODIFY: list.value.filter(a => a.changeType === 'MODIFY').length,
  SUSPEND: list.value.filter(a => a.changeType === 'SUSPEND').length
}))
const progress = computed(() => {
  const required = 4
  return Math.min(100, Math.round((confirmedCount.value / required) * 100))
})

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    const [items, chk] = await Promise.all([queryAdjustments(year.value), queryAnnualCheck(year.value)])
    list.value = items
    check.value = chk
  } catch (e) {
    list.value = []
    check.value = null
    error.value = e instanceof Error ? e.message : '调整建议加载失败'
  } finally {
    loading.value = false
  }
}

async function derive(): Promise<void> {
  try {
    await ElMessageBox.confirm(
      '将按「技能需求量 + 知识点覆盖情况」派生建议：未被现有知识点覆盖的高需求技能 → 新增课程模块；'
      + '已覆盖但需求集中的技能 → 强化考核与案例。派生结果为草案，需逐条确认后计入年度达标。',
      '从采集数据派生建议',
      { confirmButtonText: '开始派生', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  deriving.value = true
  try {
    const res = await deriveAdjustments(year.value)
    if (res.created > 0) {
      ElMessage.success(`新增 ${res.created} 条建议，跳过 ${res.skipped} 条重复项`)
    } else {
      ElMessage.info(res.note || '没有新增建议：当前建议已与数据一致')
    }
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '派生失败')
  } finally {
    deriving.value = false
  }
}

async function confirm(row: Adjustment): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认后将计入 ${year.value} 年度达标统计，确认人记为当前登录账号。`,
      '确认调整建议',
      { confirmButtonText: '确认', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  confirmingId.value = row.id
  try {
    const updated = await confirmAdjustment(row.id)
    ElMessage.success(`已确认（确认人：${updated.confirmedBy ?? '当前账号'}）`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '确认失败')
  } finally {
    confirmingId.value = null
  }
}

async function archive(): Promise<void> {
  archiving.value = true
  try {
    const report: AnnualReport = await generateAnnualReport(year.value)
    if (report.qualified) {
      ElMessage.success(`已归档：${year.value} 年度 ${report.adviceCount} 项建议，达标`)
    } else {
      ElMessage.warning(`已归档但不达标：${report.gapMessage ?? '确认项不足 4 项'}`)
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '归档失败')
  } finally {
    archiving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader :title="`${year} 级专业动态调整建议`"
                subtitle="依据岗位技能需求与知识点覆盖情况派生建议，经专业负责人确认后形成年度调整方案与配套项目清单">
      <template #actions>
        <el-select v-model="year" style="width: 116px" @change="load">
          <el-option v-for="y in yearOptions" :key="y" :value="y" :label="`${y} 年度`" />
        </el-select>
        <el-button v-if="can('REPORT_COMPILE')" :loading="archiving" @click="archive">
          <AppIcon name="report" :size="14" style="margin-right: 4px" />年度归档
        </el-button>
        <el-button v-if="can('BUSINESS_DATA_APPROVE')" type="primary" :loading="deriving" @click="derive">
          <AppIcon name="spark" :size="14" style="margin-right: 4px" />从数据派生建议
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="`加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <el-alert v-else-if="check && !check.passed" type="warning" show-icon :closable="false" class="alert"
              :title="`年度达标状态：不达标 —— ${check.message}`" />

    <div class="kpi-grid">
      <StatCard label="建议总数" :value="list.length" unit="项" icon="adjust" tone="blue" :loading="loading"
                :note="`新增 ${typeCount.ADD} · 调整 ${typeCount.MODIFY}`" />
      <StatCard label="已确认" :value="confirmedCount" unit="项" icon="check" tone="green" :loading="loading"
                note="确认后计入年度达标" />
      <StatCard label="待确认" :value="pendingCount" unit="项" icon="clock" tone="orange" :loading="loading"
                note="草案需专业负责人审阅" />
      <StatCard label="年度缺口" :value="check ? check.gap : null" unit="项" icon="target" tone="violet"
                :loading="loading" :progress="progress"
                :note="check?.passed ? '已满足 INV-04 的 4 项下限' : '需确认满 4 项（INV-04）'" />
    </div>

    <el-row :gutter="14" class="row">
      <el-col :xs="24" :sm="24" :lg="16">
        <SectionCard title="调整建议清单" :subtitle="`按优先级排序 · 共 ${filtered.length} 条`">
          <template #actions>
            <el-radio-group v-model="activeType" size="small">
              <el-radio-button value="ALL">全部 {{ typeCount.ALL }}</el-radio-button>
              <el-radio-button value="ADD">新增 {{ typeCount.ADD }}</el-radio-button>
              <el-radio-button value="MODIFY">调整 {{ typeCount.MODIFY }}</el-radio-button>
              <el-radio-button value="SUSPEND">暂停 {{ typeCount.SUSPEND }}</el-radio-button>
            </el-radio-group>
          </template>

          <div v-if="loading" class="loading-wrap" v-loading="true" />
          <el-empty v-else-if="!filtered.length" description="本年度尚无建议：点击右上「从数据派生建议」按真实技能需求生成">
            <el-button v-if="can('BUSINESS_DATA_APPROVE')" type="primary" :loading="deriving" @click="derive">从数据派生建议</el-button>
          </el-empty>

          <div v-else class="advice-list">
            <article v-for="item in filtered" :key="item.id" class="advice">
              <div class="advice-head">
                <span class="chip" :style="{ color: TYPE_META[item.changeType ?? 'ADD'].color, background: TYPE_META[item.changeType ?? 'ADD'].bg }">
                  {{ TYPE_META[item.changeType ?? 'ADD'].text }}
                </span>
                <span v-if="item.priority" class="chip"
                      :style="{ color: PRIORITY_META[item.priority].color, background: PRIORITY_META[item.priority].bg }">
                  {{ PRIORITY_META[item.priority].text }}
                </span>
                <span class="advice-title">{{ item.suggestion }}</span>
                <el-tag size="small" :type="item.status === 'CONFIRMED' ? 'success' : 'info'" effect="plain">
                  {{ item.status === 'CONFIRMED' ? '已确认' : '待确认' }}
                </el-tag>
              </div>

              <p v-if="item.basis" class="advice-basis">
                <AppIcon name="link" :size="13" />数据依据：{{ item.basis }}
              </p>

              <div v-if="item.projectList?.length" class="advice-projects">
                <span class="project-label">配套项目</span>
                <span v-for="p in item.projectList" :key="p" class="project">{{ p }}</span>
              </div>

              <div class="advice-foot">
                <span class="muted">
                  影响专业：{{ item.targetMajor ?? '—' }}
                  <template v-if="item.confirmedBy"> · 确认人 {{ item.confirmedBy }}</template>
                </span>
                <el-button v-if="item.status !== 'CONFIRMED' && can('ADJUSTMENT_CONFIRM')" type="primary" plain size="small"
                           :loading="confirmingId === item.id" @click="confirm(item)">
                  确认建议
                </el-button>
                <span v-else class="confirmed">已计入年度统计</span>
              </div>
            </article>
          </div>
        </SectionCard>
      </el-col>

      <el-col :xs="24" :sm="24" :lg="8">
        <SectionCard title="年度交付检查" :subtitle="`${year} 年度 · INV-04 要求确认 ≥ 4 项`">
          <div v-if="check" class="check">
            <div class="check-top">
              <span class="check-value">{{ check.confirmedCount }}<i>/ 4</i></span>
              <el-tag :type="check.passed ? 'success' : 'warning'" effect="light">
                {{ check.passed ? '达标' : `缺口 ${check.gap} 项` }}
              </el-tag>
            </div>
            <el-progress :percentage="progress" :stroke-width="7" :show-text="false"
                         :color="check.passed ? '#0f9d68' : '#e08a1e'" />
            <p class="check-msg">{{ check.message }}</p>
            <el-button v-if="can('REPORT_COMPILE')" size="small" :loading="archiving" @click="archive">生成年度归档记录</el-button>
          </div>
          <el-empty v-else description="暂无检查结果" :image-size="60" />
        </SectionCard>

        <SectionCard title="优先级分布" subtitle="按技能需求规模排名给出" class="row">
          <div class="prio">
            <div v-for="(v, k) in priorityCount" :key="k" class="prio-item">
              <span class="prio-dot" :style="{ background: PRIORITY_META[k].color }" />
              <span class="prio-label">{{ PRIORITY_META[k].text }}</span>
              <span class="prio-value">{{ v }}</span>
            </div>
          </div>
          <p class="note">
            优先级由"该技能在已入库岗位中的出现次数"排名决定，前 2 名为高优先级；
            未覆盖技能越多，说明课程内容与岗位需求的缺口越大。
          </p>
        </SectionCard>

        <SectionCard title="派生口径" subtitle="可复核、可追溯" class="row">
          <ul class="rule">
            <li><b>新增</b>：技能需求排名靠前，但现有知识点均未覆盖 → 新增课程模块与实训项目。</li>
            <li><b>调整</b>：已被知识点覆盖但需求集中 → 强化过程性考核与项目案例。</li>
            <li><b>幂等</b>：同年度同文本建议不重复生成，反复派生只补差异。</li>
            <li><b>达标</b>：确认项 ≥ 4 才计入年度达标，未达标如实暴露缺口。</li>
          </ul>
        </SectionCard>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.row { margin-top: 14px; }
.loading-wrap { height: 180px; }

.advice-list { display: flex; flex-direction: column; gap: 10px; }
.advice {
  border: 1px solid var(--border); border-radius: 9px; padding: 13px 14px;
  background: #fcfdff; transition: border-color 0.15s, box-shadow 0.15s;
}
.advice:hover { border-color: #cfe0f7; box-shadow: 0 4px 14px rgba(31, 95, 212, 0.06); }
.advice-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.chip { font-size: 11px; padding: 2px 7px; border-radius: 4px; font-weight: 500; }
.advice-title { font-size: 13.5px; font-weight: 600; color: var(--text); flex: 1; min-width: 200px; }
.advice-basis {
  margin: 9px 0 0; font-size: 11.5px; color: var(--text-3); line-height: 1.7;
  display: flex; align-items: flex-start; gap: 5px;
}
.advice-basis :deep(svg) { margin-top: 2px; flex-shrink: 0; }
.advice-projects { margin-top: 9px; display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.project-label { font-size: 11px; color: var(--text-3); }
.project {
  font-size: 11px; color: var(--text-2); background: #f4f7fc; border: 1px solid var(--border);
  border-radius: 4px; padding: 2px 7px;
}
.advice-foot { margin-top: 11px; display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.advice-foot .muted { font-size: 11.5px; }
.confirmed { font-size: 11.5px; color: var(--green); }

.check { display: flex; flex-direction: column; gap: 10px; }
.check-top { display: flex; align-items: center; justify-content: space-between; }
.check-value { font-size: 26px; font-weight: 600; letter-spacing: -0.5px; }
.check-value i { font-style: normal; font-size: 12px; color: var(--text-3); margin-left: 4px; font-weight: 400; }
.check-msg { font-size: 11.5px; color: var(--text-3); line-height: 1.7; margin: 0; }

.prio { display: flex; flex-direction: column; gap: 9px; }
.prio-item { display: flex; align-items: center; gap: 8px; font-size: 12.5px; }
.prio-dot { width: 7px; height: 7px; border-radius: 50%; }
.prio-label { color: var(--text-2); flex: 1; }
.prio-value { font-weight: 600; }
.note { margin: 12px 0 0; font-size: 11px; color: var(--text-3); line-height: 1.7; }

.rule { margin: 0; padding-left: 16px; font-size: 11.5px; color: var(--text-3); line-height: 1.9; }
.rule b { color: var(--text-2); }
</style>
