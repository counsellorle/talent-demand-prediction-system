<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { queryDemandInsight, type DemandInsight, type DemandRow } from '@/api/overview'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import TrendChart from '@/components/TrendChart.vue'
import RankBars from '@/components/RankBars.vue'
import AppIcon from '@/components/AppIcon.vue'

/**
 * 岗位需求与技能分析（原型 3）。
 * 筛选条件全部下推到 SQL（城市/学历/岗位关键词），页面不做二次估算；
 * 明细表按需求日期倒序，导出 CSV 也只导出当前已加载的真实行。
 */
const route = useRoute()
const router = useRouter()

const loading = ref(false)
const error = ref<string | null>(null)
const data = ref<DemandInsight | null>(null)

const filters = reactive({
  city: '' as string,
  education: '' as string,
  keyword: (route.query.keyword as string) ?? ''
})
const applied = reactive({ city: '', education: '', keyword: '' })

const page = ref(1)
const pageSize = 10

const fmt = (v: number | null | undefined): string => (v === null || v === undefined ? '—' : v.toLocaleString('zh-CN'))
const money = (v: number | null | undefined): string =>
  v === null || v === undefined ? '—' : `¥${Math.round(v).toLocaleString('zh-CN')}`

const cities = computed(() => data.value?.cities ?? [])
const educations = computed(() => data.value?.educations ?? [])
const rows = computed<DemandRow[]>(() => data.value?.rows ?? [])
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const salary = computed(() => data.value?.salary)

const categories = computed(() => (data.value?.monthly ?? []).map(p => p.period.slice(5) + '月'))
const chartSeries = computed(() => [
  { name: '需求条数', data: (data.value?.monthly ?? []).map(p => p.demand), type: 'bar' as const, color: '#1f5fd4' },
  { name: '平均月薪(元)', data: (data.value?.monthly ?? []).map(p => p.salary), type: 'line' as const, color: '#0f9d68', axis: 1 as const }
])

const filterSummary = computed(() => {
  const parts = [applied.city || '全部城市', applied.education || '全部学历']
  if (applied.keyword) parts.push(`岗位含「${applied.keyword}」`)
  return parts.join(' · ')
})

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    data.value = await queryDemandInsight({
      city: filters.city || undefined,
      education: filters.education || undefined,
      keyword: filters.keyword || undefined,
      limit: 100
    })
    applied.city = filters.city
    applied.education = filters.education
    applied.keyword = filters.keyword
    page.value = 1
  } catch (e) {
    data.value = null
    error.value = e instanceof Error ? e.message : '分析数据加载失败'
  } finally {
    loading.value = false
  }
}

function reset(): void {
  filters.city = ''
  filters.education = ''
  filters.keyword = ''
  load()
}

/** 导出当前筛选下的明细（客户端生成，内容与页面一致，不含任何补算字段）。 */
/** 导出上限：与后端 app.export.max-rows 对齐（默认 5000 行），超限提示缩小筛选范围。 */
const EXPORT_MAX_ROWS = 5000

function exportCsv(): void {
  if (!rows.value.length) {
    ElMessage.warning('当前无明细可导出')
    return
  }
  if (rows.value.length > EXPORT_MAX_ROWS) {
    ElMessage.warning(`单次最多导出 ${EXPORT_MAX_ROWS.toLocaleString('zh-CN')} 行，当前 ${rows.value.length.toLocaleString('zh-CN')} 行，请先缩小筛选范围`)
    return
  }
  const header = ['岗位名称', '城市', '学历要求', '经验要求', '薪资下限', '薪资上限', '技能要求', '需求日期']
  const lines = rows.value.map(r => [
    r.name, r.city, r.education, r.experience,
    r.salaryMin ?? '', r.salaryMax ?? '', (r.skills ?? '').replace(/,/g, '、'), r.demandDate
  ])
  const csv = [header, ...lines]
    .map(cols => cols.map(c => `"${String(c).replace(/"/g, '""')}"`).join(','))
    .join('\r\n')
  const blob = new Blob([`\ufeff${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `岗位需求明细-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader title="岗位需求与技能分析"
                subtitle="按城市、学历与岗位关键词下推筛选，呈现需求量、薪资水平与技能结构的真实分布">
      <template #actions>
        <el-button @click="exportCsv">
          <AppIcon name="download" :size="14" style="margin-right: 4px" />导出明细（≤{{ EXPORT_MAX_ROWS }} 行）
        </el-button>
        <el-button type="primary" @click="router.push('/prediction')">
          <AppIcon name="spark" :size="14" style="margin-right: 4px" />需求预测
        </el-button>
      </template>
    </PageHeader>

    <div class="filter-bar">
      <div class="filter-item">
        <span class="filter-label">城市</span>
        <el-select v-model="filters.city" placeholder="全部城市" clearable filterable size="default" style="width: 150px">
          <el-option v-for="c in cities" :key="c" :label="c" :value="c" />
        </el-select>
      </div>
      <div class="filter-item">
        <span class="filter-label">学历</span>
        <el-select v-model="filters.education" placeholder="全部学历" clearable size="default" style="width: 140px">
          <el-option v-for="e in educations" :key="e" :label="e" :value="e" />
        </el-select>
      </div>
      <div class="filter-item">
        <span class="filter-label">岗位</span>
        <el-input v-model="filters.keyword" placeholder="岗位名称关键词" clearable size="default" style="width: 190px"
                  @keyup.enter="load" />
      </div>
      <el-button type="primary" :loading="loading" @click="load">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <span class="filter-result">当前口径：{{ filterSummary }}</span>
    </div>

    <el-alert v-if="error" :title="`分析数据加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <el-empty v-else-if="data && !data.available" :description="data.note || '当前没有可用数据'" class="empty" />

    <template v-else>
      <div class="kpi-grid kpi-grid--5">
        <StatCard label="招聘需求总量" :value="data?.demandTotal" unit="条" icon="database" tone="blue" :loading="loading" />
        <StatCard label="覆盖岗位数" :value="data?.positionTotal" unit="个" icon="overview" tone="violet" :loading="loading"
                  :note="`覆盖 ${fmt(data?.cityTotal)} 个城市`" />
        <StatCard label="技能种类" :value="data?.skillTotal" unit="类" icon="spark" tone="green" :loading="loading"
                  note="按岗位技能记录去重" />
        <StatCard label="中位月薪" :value="salary?.available ? money(salary.median) : '—'" icon="target" tone="orange"
                  :loading="loading"
                  :note="salary?.available ? `P25 ${money(salary.p25)} · P75 ${money(salary.p75)}` : (salary?.note || '暂无可计算薪资')" />
        <StatCard label="招聘人数合计" :value="data?.headcountTotal" unit="人" icon="users" tone="blue" :loading="loading"
                  note="按 headcount 求和（缺失不计）" />
      </div>

      <el-row :gutter="14" class="row">
        <el-col :xs="24" :sm="24" :lg="16">
          <SectionCard title="月度需求与平均薪资" subtitle="柱：需求条数 · 线：平均月薪（有上下限记录）">
            <TrendChart :categories="categories" :series="chartSeries" :height="268" y-name="需求条数" :loading="loading" />
          </SectionCard>
        </el-col>
        <el-col :xs="24" :sm="24" :lg="8">
          <SectionCard title="城市需求分布" :subtitle="`共 ${fmt(data?.cityTotal)} 个城市`">
            <RankBars v-if="data?.cityTop?.length" :items="data.cityTop" color="#1a8fa8" unit="条" />
            <el-empty v-else description="当前筛选下无城市数据" :image-size="60" />
          </SectionCard>
        </el-col>
      </el-row>

      <el-row :gutter="14" class="row">
        <el-col :xs="24" :sm="24" :lg="16">
          <SectionCard title="岗位需求明细" :subtitle="`按需求日期倒序 · 共 ${rows.length} 行（单次最多 100 行）`" :padded="false">
            <template #actions>
              <el-button link type="primary" size="small" @click="exportCsv">导出 CSV</el-button>
            </template>
            <el-table :data="pagedRows" size="small" v-loading="loading" style="width: 100%">
              <el-table-column prop="name" label="岗位名称" min-width="180" show-overflow-tooltip />
              <el-table-column prop="city" label="城市" width="86" />
              <el-table-column prop="education" label="学历" width="96" />
              <el-table-column prop="experience" label="经验" width="100" show-overflow-tooltip />
              <el-table-column prop="salaryText" label="月薪(元)" width="120" align="right" />
              <el-table-column label="技能要求" min-width="190" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.skills" class="skills">{{ row.skills.replace(/,/g, ' · ') }}</span>
                  <span v-else class="muted">未抽取到技能</span>
                </template>
              </el-table-column>
              <el-table-column prop="demandDate" label="需求日期" width="110" />
              <template #empty><el-empty description="当前筛选下没有需求记录" :image-size="60" /></template>
            </el-table>
            <div class="pager">
              <el-pagination v-model:current-page="page" :page-size="pageSize" :total="rows.length"
                             layout="total, prev, pager, next" small background />
            </div>
          </SectionCard>
        </el-col>
        <el-col :xs="24" :sm="24" :lg="8">
          <SectionCard title="技能需求排行" subtitle="当前筛选下按技能记录数">
            <RankBars v-if="data?.skillTop?.length" :items="data.skillTop" :max="data.skillTop[0]?.count ?? null" />
            <el-empty v-else description="暂无技能数据" :image-size="60" />
          </SectionCard>
          <SectionCard title="学历结构" subtitle="当前筛选下按需求条数" class="row">
            <RankBars v-if="data?.education?.length" :items="data.education" color="#6a5acd" unit="条" />
            <el-empty v-else description="暂无学历数据" :image-size="60" />
          </SectionCard>
        </el-col>
      </el-row>
    </template>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.empty { background: #fff; border: 1px solid var(--border); border-radius: var(--radius); padding: 60px 0; }

.filter-bar {
  background: #fff; border: 1px solid var(--border); border-radius: var(--radius);
  padding: 11px 14px; display: flex; align-items: center; gap: 12px; flex-wrap: wrap;
  box-shadow: var(--shadow); margin-bottom: 14px;
}
.filter-item { display: flex; align-items: center; gap: 6px; }
.filter-label { font-size: 12px; color: var(--text-3); }
.filter-result { margin-left: auto; font-size: 11.5px; color: var(--text-3); }

.row { margin-top: 14px; }
.skills { color: var(--text-2); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; padding: 10px 14px; border-top: 1px solid var(--border); }
</style>
