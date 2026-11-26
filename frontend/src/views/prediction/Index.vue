<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { queryPrediction, type PredictionQuery, type PredictionSnapshot } from '@/api/prediction'

/**
 * M0 骨架：预测看板页面结构已就位，三态显式呈现（T-035 在 M3 补全真实数据）。
 * 加载态 / 错误态 / 空态均显式，不以空数组冒充数据（plan.md 11章）。
 */
const query = ref<PredictionQuery>({ region: '长三角', months: 12 })
const loading = ref(false)
const error = ref<string | null>(null)
const data = ref<PredictionSnapshot | null>(null)

async function load() {
  loading.value = true
  error.value = null
  try {
    data.value = await queryPrediction(query.value)
  } catch (e) {
    data.value = null
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="prediction-page">
    <el-card>
      <template #header><span>人才需求预测看板</span></template>
      <el-form :inline="true" :model="query" @submit.prevent="load">
        <el-form-item label="区域">
          <el-select v-model="query.region" style="width: 160px">
            <el-option label="长三角" value="长三角" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间窗">
          <el-select v-model="query.months" style="width: 140px">
            <el-option label="近12月" :value="12" />
            <el-option label="近24月" :value="24" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
        </el-form-item>
      </el-form>

      <el-skeleton v-if="loading" :rows="6" animated />
      <el-alert v-else-if="error" :title="`查询失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="!data" description="暂无数据" />
      <template v-else>
        <el-row :gutter="16">
          <el-col :span="6"><el-statistic title="需求指数" :value="data.demandIndex" /></el-col>
          <el-col :span="6"><el-statistic title="覆盖岗位" :value="data.jobCount" /></el-col>
          <el-col :span="6"><el-statistic title="热门技能" :value="data.skillCount" /></el-col>
          <el-col :span="6"><el-statistic title="预警数" :value="data.alertCount" /></el-col>
        </el-row>
        <el-divider />
        <p class="hint">趋势图与排行表将在 M3（T-035）接入 ECharts 渲染。</p>
      </template>
    </el-card>
  </div>
</template>

<style scoped>
.hint { color: #909399; font-size: 13px; }
</style>
