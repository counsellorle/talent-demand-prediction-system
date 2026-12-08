<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { queryOverview, type OverviewSummary } from '@/api/overview'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import TrendChart from '@/components/TrendChart.vue'
import RankBars from '@/components/RankBars.vue'
import AppIcon from '@/components/AppIcon.vue'

/**
 * 产业数据库概览（原型 2）。
 * 只展示数据库里真实发生过的统计：总量、月度趋势、技能/城市/学历分布、薪资分位、最近导入批次。
 * 无数据源时（内存模式）显示明确空态与原因，不用占位数字充数。
 */
const router = useRouter()
const loading = ref(true)
const error = ref<string | null>(null)
const months = ref(12)
const data = ref<OverviewSummary | null>(null)

const fmt = (v: number | null | undefined): string => (v === null || v === undefined ? '—' : v.toLocaleString('zh-CN'))
const money = (v: number | null | undefined): string =>
  v === null || v === undefined ? '—' : `¥${Math.round(v).toLocaleString('zh-CN')}`

const subtitle = computed(() => {
  if (!data.value?.available) return '连接数据库后展示区域人才需求的真实统计口径'
  const d = data.value
  return `已入库 ${fmt(d.demandTotal)} 条招聘需求，覆盖 ${fmt(d.enterpriseTotal)} 家企业、`
    + `${fmt(d.cityTotal)} 个城市、${fmt(d.skillTotal)} 类技能；数据更新至 ${d.dataUpdatedAt ?? '—'}`
})

const categories = computed(() => (data.value?.monthly ?? []).map(p => p.period.slice(5) + '月'))
const chartSeries = computed(() => [
  { name: '岗位需求量', data: (data.value?.monthly ?? []).map(p => p.demand), type: 'bar' as const, color: '#1f5fd4', axis: 0 as const },
  { name: '平均月薪(元)', data: (data.value?.monthly ?? []).map(p => p.salary), type: 'line' as const, color: '#e08a1e', axis: 1 as const, smooth: true }
])

const education = computed(() => (data.value?.education ?? []).slice(0, 5))
const salary = computed(() => data.value?.salary)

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

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    data.value = await queryOverview(months.value)
  } catch (e) {
    data.value = null
    error.value = e instanceof Error ? e.message : '概览数据加载失败'
  } finally {
    loading.value = false
  }
}

watch(months, load)
onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader title="产业人才需求总览" :subtitle="subtitle">
      <template #actions>
        <el-select v-model="months" size="default" style="width: 118px" @change="load">
          <el-option :value="6" label="近 6 个月" />
          <el-option :value="12" label="近 12 个月" />
          <el-option :value="24" label="近 24 个月" />
        </el-select>
        <el-button :loading="loading" @click="load">
          <AppIcon name="refresh" :size="14" style="margin-right: 4px" />刷新
        </el-button>
        <el-button type="primary" @click="router.push('/analysis')">
          进入分析<AppIcon name="arrow" :size="14" style="margin-left: 4px" />
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="`概览加载失败：${error}`" type="error" show-icon :closable="false" class="alert">
      <template #default><el-button size="small" @click="load">重试</el-button></template>
    </el-alert>

    <el-empty v-else-if="data && !data.available" :description="data.note || '当前没有可用的统计数据'" class="empty">
      <el-button type="primary" @click="router.push('/collection')">前往数据导入</el-button>
    </el-empty>

    <template v-else>
      <div class="kpi-grid">
        <StatCard label="有效岗位总数" :value="data?.demandTotal" unit="条" icon="database" tone="blue"
                  :delta="data?.monthOverMonth" delta-label="较上月" :loading="loading"
                  :note="`覆盖 ${fmt(data?.cityTotal)} 个城市`" />
        <StatCard label="入库企业数" :value="data?.enterpriseTotal" unit="家" icon="users" tone="violet"
                  :loading="loading" :note="`岗位 ${fmt(data?.positionTotal)} 个 · 来源渠道 ${data?.sourceChannels ?? 0} 类`" />
        <StatCard label="技能需求种类" :value="data?.skillTotal" unit="类" icon="spark" tone="green"
                  :loading="loading" :note="`技能记录 ${fmt(data?.skillRecordTotal)} 条`" />
        <StatCard label="AI 相关岗位占比" :value="data?.aiShare" unit="%" icon="target" tone="orange"
                  :loading="loading" :progress="data?.aiShare ?? 0"
                  :note="`AI 岗位 ${fmt(data?.aiPositionCount)} 个（按岗位名称口径）`" />
      </div>

      <el-row :gutter="14" class="row">
        <el-col :xs="24" :sm="24" :lg="16">
          <SectionCard title="岗位需求趋势" :subtitle="`按月聚合 · 近 ${months} 个月 · 含平均月薪`">
            <template #actions>
              <span class="legend-note">数值来自 recruitment_demand 月度聚合</span>
            </template>
            <TrendChart :categories="categories" :series="chartSeries" :height="272" y-name="需求量" :loading="loading" />
          </SectionCard>
        </el-col>
        <el-col :xs="24" :sm="24" :lg="8">
          <SectionCard title="技能需求排行" subtitle="按岗位技能记录数">
            <template #actions>
              <el-button link type="primary" size="small" @click="router.push('/analysis')">查看全部</el-button>
            </template>
            <RankBars :items="data?.skillTop ?? []" :max="data?.skillTop?.[0]?.count ?? null" />
          </SectionCard>
        </el-col>
      </el-row>

      <el-row :gutter="14" class="row">
        <el-col :xs="24" :sm="12" :lg="10">
          <SectionCard title="城市需求分布" subtitle="招聘需求按城市聚合">
            <RankBars v-if="data?.cityTop?.length" :items="data.cityTop" color="#1a8fa8" unit="条" />
            <el-empty v-else description="暂无城市维度数据" :image-size="60" />
          </SectionCard>
        </el-col>
        <el-col :xs="24" :sm="12" :lg="7">
          <SectionCard title="学历结构" subtitle="需求按学历要求聚合">
            <RankBars v-if="education.length" :items="education" color="#6a5acd" unit="条" />
            <el-empty v-else description="暂无学历字段" :image-size="60" />
          </SectionCard>
        </el-col>
        <el-col :xs="24" :sm="12" :lg="7">
          <SectionCard title="薪资分位" :subtitle="`样本 ${fmt(salary?.samples)} 条（有上下限记录）`">
            <div v-if="salary?.available" class="salary">
              <div class="salary-main">
                <span class="salary-value">{{ money(salary.median) }}</span>
                <span class="salary-label">中位月薪</span>
              </div>
              <div class="salary-grid">
                <div><span>P25</span><b>{{ money(salary.p25) }}</b></div>
                <div><span>平均</span><b>{{ money(salary.avg) }}</b></div>
                <div><span>P75</span><b>{{ money(salary.p75) }}</b></div>
              </div>
              <div class="salary-range">区间 {{ money(salary.min) }} – {{ money(salary.max) }}</div>
            </div>
            <el-empty v-else :description="salary?.note || '暂无可计算薪资'" :image-size="60" />
          </SectionCard>
        </el-col>
      </el-row>

      <SectionCard title="最近导入批次" subtitle="采集执行结果（抓取 / 入库 / 跳过 / 拒绝）" :padded="false" class="row">
        <template #actions>
          <el-button link type="primary" size="small" @click="router.push('/collection')">进入数据导入</el-button>
        </template>
        <el-table :data="data?.recentRuns ?? []" size="small" v-loading="loading">
          <el-table-column prop="id" label="批次" width="70" />
          <el-table-column prop="taskName" label="采集任务" min-width="220" show-overflow-tooltip />
          <el-table-column label="适配器" width="120">
            <template #default="{ row }">{{ ADAPTER_LABEL[row.adapter] ?? row.adapter }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="RUN_STATUS[row.status]?.type ?? 'info'">
                {{ RUN_STATUS[row.status]?.text ?? row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="fetched" label="抓取" width="80" align="right" />
          <el-table-column prop="inserted" label="新增" width="80" align="right" />
          <el-table-column prop="duplicated" label="幂等跳过" width="90" align="right" />
          <el-table-column prop="rejected" label="拒绝" width="70" align="right" />
          <el-table-column prop="finishedAt" label="完成时间" width="150" />
          <template #empty><el-empty description="暂无导入批次" :image-size="60" /></template>
        </el-table>
      </SectionCard>
    </template>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.empty { background: #fff; border: 1px solid var(--border); border-radius: var(--radius); padding: 60px 0; }
.row { margin-top: 14px; }
.legend-note { font-size: 11px; color: var(--text-3); }

.salary { display: flex; flex-direction: column; gap: 12px; }
.salary-main { display: flex; align-items: baseline; gap: 8px; }
.salary-value { font-size: 25px; font-weight: 600; letter-spacing: -0.5px; }
.salary-label { font-size: 11.5px; color: var(--text-3); }
.salary-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.salary-grid div {
  background: #f8fafd; border: 1px solid var(--border); border-radius: 7px;
  padding: 8px 9px; display: flex; flex-direction: column; gap: 3px;
}
.salary-grid span { font-size: 10.5px; color: var(--text-3); }
.salary-grid b { font-size: 12.5px; font-weight: 600; }
.salary-range { font-size: 11px; color: var(--text-3); }
</style>
