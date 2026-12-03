<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import {
  queryPrediction, queryWarnings, submitEvaluation,
  type PredictionQuery, type PredictionSnapshot, type WarningResult
} from '@/api/prediction'

/**
 * 多维分析：按维度查看预测快照、预警与模型评估提交。
 * 与预测看板共用数据契约，侧重维度切换与评估记录（T-033）。
 * 三态显式；ECharts 实例在卸载时销毁。
 */
const query = ref<PredictionQuery>({ dimension: 'SKILL' })
const loading = ref(false)
const error = ref<string | null>(null)
const snapshot = ref<PredictionSnapshot | null>(null)
const warnings = ref<WarningResult | null>(null)

const chartEl = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null

const evalVisible = ref(false)
const evalSubmitting = ref(false)
const evalError = ref<string | null>(null)
const evalForm = ref({ modelCode: 'demand-forecast', modelVersion: 'v1.0', period: '', resultSummary: '' })

async function load() {
  loading.value = true
  error.value = null
  try {
    const [snap, warn] = await Promise.all([
      queryPrediction(query.value),
      queryWarnings(query.value.dimension || 'SKILL')
    ])
    snapshot.value = snap
    warnings.value = warn
    await nextTick()
    renderChart()
  } catch (e) {
    snapshot.value = null
    warnings.value = null
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!snapshot.value || !chartEl.value) return
  if (!chart) chart = echarts.init(chartEl.value)
  const ranking = snapshot.value.ranking.slice(0, 10)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 100 },
    xAxis: { type: 'value', name: '热度' },
    yAxis: { type: 'category', data: ranking.map(r => r.skill).reverse() },
    series: [{
      name: '维度热度', type: 'bar', data: ranking.map(r => r.heat).reverse(),
      itemStyle: { color: '#409EFF' }
    }]
  }, true)
}

function resize() { chart?.resize() }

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
  chart?.dispose()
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
            <el-option label="技能" value="SKILL" />
            <el-option label="岗位" value="POSITION" />
            <el-option label="区域" value="REGION" />
            <el-option label="时间" value="TIME" />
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
        <el-row :gutter="16">
          <el-col :span="8"><el-statistic title="需求指数" :value="snapshot.demandIndex" /></el-col>
          <el-col :span="8"><el-statistic title="覆盖岗位" :value="snapshot.jobCount" /></el-col>
          <el-col :span="8"><el-statistic title="热门技能" :value="snapshot.skillCount" /></el-col>
        </el-row>
        <el-divider content-position="left">维度排行</el-divider>
        <div ref="chartEl" class="chart"></div>

        <el-divider content-position="left">维度明细</el-divider>
        <el-table v-if="snapshot.ranking.length" :data="snapshot.ranking" size="small" border>
          <el-table-column prop="skill" label="维度项" />
          <el-table-column prop="heat" label="热度" />
          <el-table-column prop="level" label="等级" width="90" />
        </el-table>
        <el-alert v-else :closable="false" type="info" title="当前维度无排行数据" />

        <el-divider content-position="left">预警</el-divider>
        <el-alert v-if="warnings && warnings.warnings.length === 0" :closable="false"
                  type="info" :title="warnings.reason || '当前维度无预警'" />
        <el-table v-else-if="warnings" :data="warnings.warnings" size="small" border>
          <el-table-column prop="item" label="维度项" />
          <el-table-column prop="level" label="预警等级" />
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
.chart { height: 300px; width: 100%; }
</style>
