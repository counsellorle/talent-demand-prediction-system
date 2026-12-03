<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import {
  queryPrediction, queryWarnings, submitEvaluation,
  type PredictionQuery, type PredictionSnapshot, type WarningResult
} from '@/api/prediction'
import { aggregateTrend, type AggregatedPoint } from '@/utils/trend'

/**
 * 多维分析：按维度查看预测快照、趋势曲线、跨维度对比、预警与模型评估提交。
 * 与预测看板共用数据契约，侧重维度切换、趋势可视化与评估记录（T-033）。
 * 三态显式：加载骨架 / 空态 el-empty / 错误态 el-alert，不以空数组或伪造曲线冒充数据。
 * 图表数据全部来自后端快照，前端仅做按 period 聚合与指数归一，不生成任何数值。
 */
interface DimensionMeta { key: string; label: string; color: string }

const DIMENSIONS: DimensionMeta[] = [
  { key: 'SKILL', label: '技能', color: '#409EFF' },
  { key: 'POSITION', label: '岗位', color: '#67C23A' },
  { key: 'REGION', label: '区域', color: '#E6A23C' },
  { key: 'TIME', label: '时间', color: '#F56C6C' }
]

interface CompareSeries { key: string; label: string; color: string; values: Array<number | null> }

const query = ref<PredictionQuery>({ dimension: 'SKILL' })
const loading = ref(false)
const error = ref<string | null>(null)
const partialError = ref<string | null>(null)
const snapshot = ref<PredictionSnapshot | null>(null)
/** 各维度快照缓存，用于跨维度对比曲线 */
const snapshots = ref<Record<string, PredictionSnapshot | null>>({})
const warnings = ref<WarningResult | null>(null)
/** 对比曲线口径：index=各维度均值为 100 的相对指数；raw=原始需求量（默认，量级差异可见） */
const compareMode = ref<'index' | 'raw'>('raw')

const trendEl = ref<HTMLDivElement | null>(null)
const compareEl = ref<HTMLDivElement | null>(null)
const rankEl = ref<HTMLDivElement | null>(null)
let trendChart: echarts.ECharts | null = null
let compareChart: echarts.ECharts | null = null
let rankChart: echarts.ECharts | null = null

const evalVisible = ref(false)
const evalSubmitting = ref(false)
const evalError = ref<string | null>(null)
const evalForm = ref({ modelCode: 'demand-forecast', modelVersion: 'v1.0', period: '', resultSummary: '' })

/** 同一 period 可能来自多批次预测结果，按 period 取均值聚合，避免重复累加虚高（见 utils/trend） */
const trendPoints = computed<AggregatedPoint[]>(() => aggregateTrend(snapshot.value?.trend))

const compareXAxis = computed<string[]>(() => {
  const set = new Set<string>()
  for (const dim of DIMENSIONS) {
    const snap = snapshots.value[dim.key]
    if (!snap) continue
    for (const p of aggregateTrend(snap.trend)) set.add(p.period)
  }
  return Array.from(set).sort((a, b) => a.localeCompare(b))
})

const compareSeries = computed<CompareSeries[]>(() => {
  const axis = compareXAxis.value
  const series: CompareSeries[] = []
  for (const dim of DIMENSIONS) {
    const snap = snapshots.value[dim.key]
    if (!snap) continue
    const points = aggregateTrend(snap.trend)
    if (!points.length) continue
    const mean = points.reduce((s, p) => s + p.value, 0) / points.length
    const byPeriod = new Map(points.map(p => [p.period, p.value]))
    const values = axis.map(period => {
      const v = byPeriod.get(period)
      if (v === undefined) return null
      if (compareMode.value === 'raw' || mean === 0) return v
      return Number(((v / mean) * 100).toFixed(1))
    })
    series.push({ key: dim.key, label: dim.label, color: dim.color, values })
  }
  return series
})

const rankHeight = computed(() => Math.max(240, Math.min(snapshot.value?.ranking.length || 0, 10) * 30 + 70))

const currentDimensionLabel = computed(
  () => DIMENSIONS.find(d => d.key === (query.value.dimension || 'SKILL'))?.label || '技能'
)

async function load() {
  loading.value = true
  error.value = null
  partialError.value = null
  const current = query.value.dimension || 'SKILL'
  try {
    // 每个维度独立请求：当前维度失败视为整体失败，其余维度失败仅提示（不静默丢数据）
    const others = DIMENSIONS.filter(d => d.key !== current)
    const [currentResp, warnResp] = await Promise.allSettled([
      queryPrediction({ dimension: current }),
      queryWarnings(current)
    ] as const)
    const otherResps = await Promise.allSettled(others.map(d => queryPrediction({ dimension: d.key })))

    if (currentResp.status === 'rejected') throw currentResp.reason
    snapshot.value = currentResp.value
    warnings.value = warnResp.status === 'fulfilled' ? warnResp.value : null

    const next: Record<string, PredictionSnapshot | null> = { [current]: currentResp.value }
    const failed: string[] = []
    others.forEach((dim, idx) => {
      const r = otherResps[idx]
      if (r.status === 'fulfilled') {
        // data=null 表示该维度尚无预测结果，属正常空态，不提示为故障
        if (r.value) next[dim.key] = r.value
      } else {
        failed.push(dim.label)
      }
    })
    snapshots.value = next
    if (failed.length) partialError.value = `${failed.join('、')}维度数据暂不可用，对比曲线仅展示可用维度`
  } catch (e) {
    snapshot.value = null
    warnings.value = null
    snapshots.value = {}
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
  // 必须等 loading 关闭、骨架屏换成图表容器后再初始化，否则 ref 为空导致图表不渲染
  if (!error.value) {
    await nextTick()
    renderCharts()
  }
}

function renderCharts() {
  renderTrend()
  renderCompare()
  renderRank()
}

function ensureChart(el: HTMLDivElement | null, inst: echarts.ECharts | null): echarts.ECharts | null {
  if (!el) return inst
  return inst || echarts.init(el)
}

function renderTrend() {
  if (!trendEl.value || !trendPoints.value.length) return
  trendChart = ensureChart(trendEl.value, trendChart)
  if (!trendChart) return
  const periods = trendPoints.value.map(p => p.period)
  const values = trendPoints.value.map(p => p.value)
  trendChart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'cross', label: { backgroundColor: '#606266' } }
    },
    grid: { left: 56, right: 28, top: 36, bottom: 40 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: periods,
      axisLine: { lineStyle: { color: '#DCDFE6' } },
      axisLabel: { color: '#606266' }
    },
    yAxis: {
      type: 'value',
      name: '需求量',
      nameTextStyle: { color: '#909399' },
      splitLine: { lineStyle: { color: '#F0F2F5' } },
      axisLabel: { color: '#606266' }
    },
    series: [{
      name: `${currentDimensionLabel.value}需求`,
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 7,
      showSymbol: true,
      lineStyle: { width: 3, color: '#409EFF' },
      itemStyle: { color: '#409EFF', borderColor: '#fff', borderWidth: 2 },
      label: { show: true, position: 'top', color: '#409EFF', fontSize: 11 },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(64,158,255,0.32)' },
          { offset: 1, color: 'rgba(64,158,255,0.02)' }
        ])
      },
      markLine: {
        silent: true,
        symbol: 'none',
        lineStyle: { type: 'dashed', color: '#E6A23C' },
        label: { formatter: '均值 {c}', color: '#E6A23C', position: 'insideEndTop' },
        data: [{ type: 'average', name: '均值' }]
      },
      data: values
    }]
  }, true)
}

function renderCompare() {
  if (!compareEl.value || !compareSeries.value.length) return
  compareChart = ensureChart(compareEl.value, compareChart)
  if (!compareChart) return
  const current = query.value.dimension || 'SKILL'
  compareChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0, icon: 'roundRect', itemWidth: 12, itemHeight: 4, textStyle: { color: '#606266' } },
    grid: { left: 60, right: 28, top: 48, bottom: 40 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: compareXAxis.value,
      axisLine: { lineStyle: { color: '#DCDFE6' } },
      axisLabel: { color: '#606266' }
    },
    yAxis: {
      type: 'value',
      name: compareMode.value === 'index' ? '相对指数（均值=100）' : '需求量',
      nameTextStyle: { color: '#909399', align: 'left' },
      splitLine: { lineStyle: { color: '#F0F2F5' } },
      axisLabel: { color: '#606266' }
    },
    series: compareSeries.value.map((s, i) => ({
      name: s.label,
      type: 'line',
      smooth: true,
      symbol: ['circle', 'rect', 'triangle', 'diamond'][i % 4],
      symbolSize: s.key === current ? 7 : 6,
      connectNulls: true,
      lineStyle: {
        width: s.key === current ? 3 : 2,
        color: s.color,
        type: s.key === current ? 'solid' : 'dashed',
        opacity: s.key === current ? 1 : 0.8
      },
      itemStyle: { color: s.color },
      emphasis: { focus: 'series' },
      data: s.values
    }))
  }, true)
}

function renderRank() {
  if (!rankEl.value) return
  const ranking = (snapshot.value?.ranking || []).slice(0, 10)
  if (!ranking.length) return
  rankChart = ensureChart(rankEl.value, rankChart)
  if (!rankChart) return
  const ordered = [...ranking].reverse()
  const colorOf = (level: string) => (level === '高' ? '#F56C6C' : level === '中' ? '#E6A23C' : '#909399')
  rankChart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 120, right: 48, top: 16, bottom: 24 },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#F0F2F5' } },
      axisLabel: { color: '#606266' }
    },
    yAxis: {
      type: 'category',
      data: ordered.map(r => r.skill),
      axisLine: { lineStyle: { color: '#DCDFE6' } },
      axisLabel: {
        color: '#606266',
        formatter: (v: string) => (v.length > 10 ? `${v.slice(0, 10)}…` : v)
      }
    },
    series: [{
      name: '维度热度',
      type: 'bar',
      barMaxWidth: 18,
      data: ordered.map(r => ({ value: r.heat, itemStyle: { color: colorOf(r.level), borderRadius: [0, 4, 4, 0] } })),
      label: { show: true, position: 'right', color: '#606266' }
    }]
  }, true)
}

function resize() {
  trendChart?.resize()
  compareChart?.resize()
  rankChart?.resize()
}

/** 对比口径切换只重绘，不重新请求后端 */
function onCompareModeChange() {
  nextTick(renderCompare)
}

async function submitEval() {
  evalError.value = null
  if (!evalForm.value.period.trim() || !evalForm.value.resultSummary.trim()) {
    evalError.value = '评估周期与结果摘要为必填项'
    return
  }
  evalSubmitting.value = true
  try {
    await submitEvaluation({
      modelCode: evalForm.value.modelCode,
      modelVersion: evalForm.value.modelVersion,
      period: evalForm.value.period,
      resultSummary: evalForm.value.resultSummary
    })
    evalVisible.value = false
  } catch (e) {
    evalError.value = e instanceof Error ? e.message : '提交失败'
  } finally {
    evalSubmitting.value = false
  }
}

window.addEventListener('resize', resize)
onMounted(load)
onBeforeUnmount(() => {
  trendChart?.dispose()
  compareChart?.dispose()
  rankChart?.dispose()
  window.removeEventListener('resize', resize)
})
</script>

<template>
  <div class="analysis-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>多维分析</span>
          <el-button type="primary" size="small" @click="evalVisible = true">提交模型评估</el-button>
        </div>
      </template>

      <el-form :inline="true" :model="query">
        <el-form-item label="分析维度">
          <el-select v-model="query.dimension" style="width: 140px" @change="load">
            <el-option v-for="d in DIMENSIONS" :key="d.key" :label="d.label" :value="d.key" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button :loading="loading" @click="load">刷新</el-button>
        </el-form-item>
      </el-form>

      <el-skeleton v-if="loading" :rows="8" animated />
      <el-alert v-else-if="error" :title="`分析加载失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="!snapshot" description="暂无数据，请先在预测看板运行预测" />
      <template v-else>
        <el-alert v-if="partialError" :title="partialError" type="warning" show-icon :closable="false"
                  style="margin-bottom: 12px" />

        <el-row :gutter="16">
          <el-col :span="6"><el-statistic title="需求指数" :value="snapshot.demandIndex" /></el-col>
          <el-col :span="6"><el-statistic title="覆盖岗位" :value="snapshot.jobCount" /></el-col>
          <el-col :span="6"><el-statistic title="热门技能" :value="snapshot.skillCount" /></el-col>
          <el-col :span="6"><el-statistic title="预警数" :value="snapshot.alertCount" /></el-col>
        </el-row>

        <el-divider content-position="left">{{ currentDimensionLabel }}需求趋势</el-divider>
        <div v-if="trendPoints.length" ref="trendEl" class="chart chart-lg"></div>
        <el-empty v-else description="该维度暂无趋势数据（预测结果未包含时间序列）" :image-size="80" />

        <el-divider content-position="left">
          <div class="divider-with-action">
            <span>跨维度对比</span>
            <el-radio-group v-model="compareMode" size="small" @change="onCompareModeChange">
              <el-radio-button value="index">相对指数</el-radio-button>
              <el-radio-button value="raw">原始值</el-radio-button>
            </el-radio-group>
          </div>
        </el-divider>
        <div v-if="compareSeries.length" ref="compareEl" class="chart chart-lg"></div>
        <el-empty v-else description="暂无可对比的维度趋势数据" :image-size="80" />

        <el-divider content-position="left">维度排行</el-divider>
        <div ref="rankEl" class="chart" :style="{ height: `${rankHeight}px` }"></div>

        <el-divider content-position="left">维度明细</el-divider>
        <el-table v-if="snapshot.ranking.length" :data="snapshot.ranking" size="small" border max-height="320">
          <el-table-column type="index" label="#" width="56" />
          <el-table-column prop="skill" label="维度项" min-width="180" />
          <el-table-column prop="heat" label="热度" width="120" sortable />
          <el-table-column prop="level" label="等级" width="90">
            <template #default="{ row }">
              <el-tag :type="row.level === '高' ? 'danger' : row.level === '中' ? 'warning' : 'info'" size="small">
                {{ row.level }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-alert v-else :closable="false" type="info" title="当前维度无排行数据" />

        <el-divider content-position="left">预警</el-divider>
        <el-alert v-if="warnings && warnings.warnings.length === 0" :closable="false"
                  type="info" :title="warnings.reason || '当前维度无预警'" />
        <el-table v-else-if="warnings" :data="warnings.warnings" size="small" border>
          <el-table-column prop="item" label="维度项" />
          <el-table-column prop="level" label="预警等级" width="110" />
          <el-table-column prop="basis" label="依据（可追溯）" />
        </el-table>
      </template>
    </el-card>

    <el-dialog v-model="evalVisible" title="提交模型评估" width="520px">
      <el-alert v-if="evalError" :title="evalError" type="error" show-icon :closable="false"
                style="margin-bottom: 12px" />
      <el-form :model="evalForm" label-width="100px">
        <el-form-item label="模型编码"><el-input v-model="evalForm.modelCode" /></el-form-item>
        <el-form-item label="模型版本"><el-input v-model="evalForm.modelVersion" /></el-form-item>
        <el-form-item label="评估周期" required>
          <el-input v-model="evalForm.period" placeholder="如：2026-02" />
        </el-form-item>
        <el-form-item label="结果摘要" required>
          <el-input v-model="evalForm.resultSummary" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="evalVisible = false">取消</el-button>
        <el-button type="primary" :loading="evalSubmitting" @click="submitEval">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.analysis-page { padding: 8px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.chart { height: 280px; width: 100%; }
.chart-lg { height: 320px; }
.divider-with-action { display: flex; align-items: center; gap: 12px; }
</style>
