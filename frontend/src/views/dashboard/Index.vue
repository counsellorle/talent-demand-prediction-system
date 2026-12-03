<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import {
  queryPrediction, queryWarnings,
  type PredictionSnapshot, type WarningResult
} from '@/api/prediction'
import { aggregateTrend } from '@/utils/trend'

/**
 * 工作台：聚合预测概览、需求趋势曲线、预警提示与快捷入口。
 * 三态显式：加载骨架、空态 el-empty、错误态 el-alert，不伪造数据。
 */
const router = useRouter()
const loading = ref(false)
const error = ref<string | null>(null)
const snapshot = ref<PredictionSnapshot | null>(null)
const warnings = ref<WarningResult | null>(null)

const trendEl = ref<HTMLDivElement | null>(null)
let trendChart: echarts.ECharts | null = null
const trendPoints = computed(() => aggregateTrend(snapshot.value?.trend))

const quickEntries = [
  { title: '数据采集', path: '/collection', desc: '配置采集任务，接入合法公开数据' },
  { title: '预测看板', path: '/prediction', desc: '运行预测，查看趋势与预警' },
  { title: '多维分析', path: '/analysis', desc: '按维度查看预测结果与模型评估' },
  { title: '课程体系', path: '/curriculum', desc: '课程、知识点与项目案例维护' },
  { title: '报告中心', path: '/report', desc: '生成与下载 Word/Excel/PDF 报告' },
  { title: '系统管理', path: '/system', desc: '用户、角色与审计日志' }
]

async function load() {
  loading.value = true
  error.value = null
  try {
    const [snap, warn] = await Promise.all([
      queryPrediction({ dimension: 'SKILL' }),
      queryWarnings('SKILL')
    ])
    snapshot.value = snap
    warnings.value = warn
  } catch (e) {
    snapshot.value = null
    warnings.value = null
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
  // 骨架屏关闭后再初始化图表，确保图表容器已挂载
  if (!error.value) {
    await nextTick()
    renderTrend()
  }
}

function renderTrend() {
  if (!trendEl.value || !trendPoints.value.length) return
  if (!trendChart) trendChart = echarts.init(trendEl.value)
  trendChart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 52, right: 40, top: 24, bottom: 34 },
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
      name: '技能需求',
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 6,
      lineStyle: { width: 3, color: '#409EFF' },
      itemStyle: { color: '#409EFF', borderColor: '#fff', borderWidth: 2 },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(64,158,255,0.30)' },
          { offset: 1, color: 'rgba(64,158,255,0.02)' }
        ])
      },
      data: trendPoints.value.map(p => p.value)
    }]
  }, true)
}

function resize() { trendChart?.resize() }

window.addEventListener('resize', resize)
onMounted(load)
onBeforeUnmount(() => {
  trendChart?.dispose()
  window.removeEventListener('resize', resize)
})
</script>

<template>
  <div class="dashboard-page">
    <el-card>
      <template #header><span>工作台 · 人才需求概览</span></template>

      <el-skeleton v-if="loading" :rows="6" animated />
      <el-alert v-else-if="error" :title="`概览加载失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="!snapshot" description="暂无预测数据，请前往预测看板运行预测" />
      <template v-else>
        <el-row :gutter="16">
          <el-col :span="6"><el-statistic title="需求指数" :value="snapshot.demandIndex" /></el-col>
          <el-col :span="6"><el-statistic title="覆盖岗位" :value="snapshot.jobCount" /></el-col>
          <el-col :span="6"><el-statistic title="热门技能" :value="snapshot.skillCount" /></el-col>
          <el-col :span="6"><el-statistic title="预警数" :value="snapshot.alertCount" /></el-col>
        </el-row>
        <el-alert v-if="snapshot.conclusion" :closable="false" type="info" style="margin-top: 14px"
                  :title="`预测结论：${snapshot.conclusion}`" />
        <el-alert v-if="warnings && warnings.warnings.length > 0" :closable="false" type="warning"
                  style="margin-top: 10px" show-icon
                  :title="`当前有 ${warnings.warnings.length} 条技能预警，请前往预测看板查看`" />

        <el-divider content-position="left">需求趋势（技能维度）</el-divider>
        <div v-if="trendPoints.length" ref="trendEl" class="trend-chart"></div>
        <el-empty v-else description="该预测结果暂无时间序列数据" :image-size="70" />
      </template>
    </el-card>

    <el-card style="margin-top: 16px">
      <template #header><span>快捷入口</span></template>
      <el-row :gutter="16">
        <el-col v-for="entry in quickEntries" :key="entry.path" :span="8" style="margin-bottom: 16px">
          <el-card shadow="hover" class="entry-card" @click="router.push(entry.path)">
            <div class="entry-title">{{ entry.title }}</div>
            <div class="entry-desc">{{ entry.desc }}</div>
          </el-card>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>

<style scoped>
.dashboard-page { padding: 8px; }
.trend-chart { height: 260px; width: 100%; }
.entry-card { cursor: pointer; }
.entry-title { font-weight: 600; color: #303133; margin-bottom: 6px; }
.entry-desc { font-size: 12px; color: #909399; }
</style>
