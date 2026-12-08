<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import echarts, { type ECharts } from '@/utils/echarts'
import {
  queryPrediction, queryWarnings, runPrediction, getTask,
  type PredictionQuery, type PredictionSnapshot, type WarningResult,
  type PredictionSample, type TaskView
} from '@/api/prediction'
import { aggregateTrend } from '@/utils/trend'

/**
 * T-035 预测看板：趋势/排行/预警可视化（ECharts）。
 * 三态显式：加载态骨架、空态 el-empty、错误态 el-alert，不以空数组冒充数据（plan 11章）。
 * 支持触发预测并按间隔轮询任务进度（T-034/T-036，AC-28/29）。
 */
const query = ref<PredictionQuery>({ dimension: 'SKILL' })
const loading = ref(false)
const error = ref<string | null>(null)
const data = ref<PredictionSnapshot | null>(null)
const warnings = ref<WarningResult | null>(null)
const trendPoints = computed(() => aggregateTrend(data.value?.trend))

const trendChart = ref<HTMLDivElement | null>(null)
const rankingChart = ref<HTMLDivElement | null>(null)
let trendInstance: ECharts | null = null
let rankingInstance: ECharts | null = null

// 触发预测输入（公开数据决策 OPEN-06：默认来源标注为公开招聘数据）
const running = ref(false)
const task = ref<TaskView | null>(null)
const pollTimer = ref<number | null>(null)
const samplePeriod = ref('2026-02')
const sampleValue = ref(120)

async function load() {
  loading.value = true
  error.value = null
  try {
    const [snapshot, warn] = await Promise.all([
      queryPrediction(query.value),
      queryWarnings(query.value.dimension || 'SKILL')
    ])
    data.value = snapshot
    warnings.value = warn
  } catch (e) {
    data.value = null
    warnings.value = null
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
  // 骨架屏关闭后再初始化图表，确保图表容器已挂载，否则 ref 为空、画布不生成
  if (!error.value) {
    await nextTick()
    renderCharts()
  }
}

function renderCharts() {
  if (!data.value) return
  if (trendChart.value && trendPoints.value.length) {
    if (!trendInstance) trendInstance = echarts.init(trendChart.value)
    trendInstance.setOption({
      tooltip: { trigger: 'axis', axisPointer: { type: 'cross', label: { backgroundColor: '#606266' } } },
      grid: { left: 52, right: 44, top: 30, bottom: 36 },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: trendPoints.value.map(p => p.period),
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
        name: '需求量', type: 'line', smooth: true,
        symbol: 'circle', symbolSize: 7,
        lineStyle: { width: 3, color: '#409EFF' },
        itemStyle: { color: '#409EFF', borderColor: '#fff', borderWidth: 2 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(64,158,255,0.30)' },
            { offset: 1, color: 'rgba(64,158,255,0.02)' }
          ])
        },
        markLine: {
          silent: true, symbol: 'none',
          lineStyle: { type: 'dashed', color: '#E6A23C' },
          label: { formatter: '均值 {c}', color: '#E6A23C', position: 'insideEndTop' },
          data: [{ type: 'average', name: '均值' }]
        },
        data: trendPoints.value.map(p => p.value)
      }]
    }, true)
  }
  if (rankingChart.value) {
    if (!rankingInstance) rankingInstance = echarts.init(rankingChart.value)
    const ranking = data.value.ranking.slice(0, 10)
    rankingInstance.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 90 },
      xAxis: { type: 'value' },
      yAxis: { type: 'category', data: ranking.map(r => r.skill).reverse() },
      series: [{
        name: '热度', type: 'bar',
        data: ranking.map(r => r.heat).reverse(),
        itemStyle: { color: '#67C23A' }
      }]
    }, true)
  }
}

function resize() {
  trendInstance?.resize()
  rankingInstance?.resize()
}

function stopPolling() {
  if (pollTimer.value !== null) {
    window.clearInterval(pollTimer.value)
    pollTimer.value = null
  }
}

function startPolling(taskId: number) {
  stopPolling()
  pollTimer.value = window.setInterval(async () => {
    try {
      const t = await getTask(taskId)
      task.value = t
      if (t.status === 'DONE' || t.status === 'FAILED' || t.status === 'DEAD_LETTER') {
        stopPolling()
        running.value = false
        await load()
      }
    } catch (e) {
      stopPolling()
      running.value = false
      error.value = `任务进度查询失败: ${e instanceof Error ? e.message : '未知错误'}`
    }
  }, 1000)
}

async function triggerRun() {
  running.value = true
  error.value = null
  task.value = null
  // 运行预测的维度必须与当前查询维度一致，否则会生成另一维度的结果、页面看起来"没反应"
  const dimension = query.value.dimension || 'SKILL'
  const demo: Record<string, { value: string; base: number }> = {
    SKILL: { value: 'Java开发', base: 100 },
    POSITION: { value: '后端开发工程师', base: 80 },
    REGION: { value: '南京', base: 60 },
    TIME: { value: samplePeriod.value, base: 100 }
  }
  const picked = demo[dimension] || demo.SKILL
  const samples: PredictionSample[] = [
    { period: '2026-01', dimensionValue: picked.value, demand: picked.base, sourceChannel: '公开招聘数据' },
    { period: samplePeriod.value, dimensionValue: picked.value, demand: sampleValue.value, sourceChannel: '公开招聘数据' }
  ]
  try {
    const resp = await runPrediction({ dimension, samples })
    task.value = resp.task
    startPolling(resp.taskId)
  } catch (e) {
    running.value = false
    error.value = `预测触发失败: ${e instanceof Error ? e.message : '未知错误'}`
  }
}

watch(() => query.value.dimension, () => load())
onMounted(load)
onBeforeUnmount(() => {
  stopPolling()
  trendInstance?.dispose()
  rankingInstance?.dispose()
  window.removeEventListener('resize', resize)
})
window.addEventListener('resize', resize)
</script>

<template>
  <div class="prediction-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>人才需求预测看板</span>
          <el-button type="primary" size="small" :loading="running" @click="triggerRun">运行预测</el-button>
        </div>
      </template>

      <el-form :inline="true" :model="query" @submit.prevent="load">
        <el-form-item label="维度">
          <el-select v-model="query.dimension" style="width: 140px">
            <el-option label="技能" value="SKILL" />
            <el-option label="岗位" value="POSITION" />
            <el-option label="区域" value="REGION" />
            <el-option label="时间" value="TIME" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="default" :loading="loading" @click="load">查询</el-button>
        </el-form-item>
      </el-form>

      <!-- 任务进度（T-036 / AC-28/29） -->
      <el-alert v-if="task" :closable="false" style="margin-bottom: 12px"
                :type="task.status === 'FAILED' || task.status === 'DEAD_LETTER' ? 'error' : 'info'">
        <template #title>
          任务 #{{ task.id }} · {{ task.status }} · {{ task.progress }}%
          <span v-if="task.errorContext"> · {{ task.errorContext }}</span>
        </template>
        <el-progress :percentage="task.progress" :status="task.status === 'FAILED' ? 'exception' : undefined" />
      </el-alert>

      <el-skeleton v-if="loading" :rows="8" animated />
      <el-alert v-else-if="error" :title="`查询失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="!data" description="暂无预测数据，请先运行预测" />
      <template v-else>
        <el-row :gutter="16">
          <el-col :span="6"><el-statistic title="需求指数" :value="data.demandIndex" /></el-col>
          <el-col :span="6"><el-statistic title="覆盖岗位" :value="data.jobCount" /></el-col>
          <el-col :span="6"><el-statistic title="热门技能" :value="data.skillCount" /></el-col>
          <el-col :span="6"><el-statistic title="预警数" :value="data.alertCount" /></el-col>
        </el-row>

        <el-alert v-if="data.conclusion" :closable="false" type="info" style="margin-top: 12px"
                  :title="`预测结论：${data.conclusion}`" />

        <el-row :gutter="16" style="margin-top: 16px">
          <el-col :span="12">
            <div class="section-title">需求趋势</div>
            <div v-if="trendPoints.length" ref="trendChart" class="chart"></div>
            <el-empty v-else description="预测结果暂不包含时间序列" :image-size="70" />
          </el-col>
          <el-col :span="12">
            <div class="section-title">维度热度排行</div>
            <div ref="rankingChart" class="chart"></div>
          </el-col>
        </el-row>

        <el-divider content-position="left">预警</el-divider>
        <el-alert v-if="warnings && warnings.warnings.length === 0" :closable="false"
                  type="warning" :title="warnings.reason || '当前无预警'" show-icon />
        <el-table v-else-if="warnings" :data="warnings.warnings" size="small" border>
          <el-table-column prop="item" label="维度项" />
          <el-table-column prop="level" label="预警等级" />
          <el-table-column prop="growth" label="环比变化" :formatter="(r: any) => `${(r.growth * 100).toFixed(1)}%`" />
          <el-table-column prop="basis" label="依据（可追溯）" />
        </el-table>
      </template>
    </el-card>
  </div>
</template>

<style scoped>
.prediction-page { padding: 8px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.section-title { font-weight: 600; margin-bottom: 8px; color: #303133; }
.chart { height: 300px; width: 100%; }
</style>
