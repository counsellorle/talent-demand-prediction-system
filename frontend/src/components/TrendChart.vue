<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch, nextTick } from 'vue'
import echarts, { type ECharts } from '@/utils/echarts'

/**
 * ECharts 折线/柱状封装。数据全部由父组件从后端统计结果传入，
 * 本组件只负责绘制与自适应，不生成、不推算任何数值。
 */
export interface ChartSeries {
  name: string
  data: Array<number | null>
  type?: 'line' | 'bar'
  color?: string
  area?: boolean
  axis?: 0 | 1
  smooth?: boolean
  dashed?: boolean
}

const props = withDefaults(defineProps<{
  categories: string[]
  series: ChartSeries[]
  height?: number
  yName?: string
  y2Name?: string
  showLegend?: boolean
  barWidth?: number
  /** 首次加载中：不要显示「暂无数据」，否则数据到达前后会误报一次空态 */
  loading?: boolean
}>(), {
  height: 260,
  yName: '',
  y2Name: '',
  showLegend: true,
  barWidth: 14,
  loading: false
})

const el = ref<HTMLDivElement | null>(null)
let chart: ECharts | null = null
let observer: ResizeObserver | null = null

const PALETTE = ['#1f5fd4', '#0f9d68', '#e08a1e', '#6a5acd', '#1a8fa8']

/**
 * 柱宽：数据点很少（1–3 个月）时固定 14px 会变成一根细线，
 * 看起来像渲染错误。少量数据时加粗到 30px，让单根柱子的视觉重量合理。
 */
const barWidthPx = computed(() => (props.categories.length <= 3 ? Math.max(props.barWidth, 30) : props.barWidth))

/** 首屏加载且还没有任何数据时才显示占位层（已有数据时刷新不遮挡图表）。 */
const showPlaceholder = computed(
  () => props.loading && !props.series.some(s => s.data.some(v => v !== null && v !== undefined)))

function render() {
  if (!el.value) return
  if (!chart) chart = echarts.init(el.value)
  const hasData = props.series.some(s => s.data.some(v => v !== null && v !== undefined))
  chart.setOption({
    color: PALETTE,
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#c9d6ea' } },
      backgroundColor: 'rgba(23,38,60,0.92)',
      borderWidth: 0,
      textStyle: { color: '#fff', fontSize: 12 },
      // null 表示该期样本不足（后端已置空），显式说明而不是显示 0
      formatter: (params: any) => {
        const list = Array.isArray(params) ? params : [params]
        const title = list.length ? list[0].axisValue : ''
        const lines = list.map((p: any) => {
          const v = p.value === null || p.value === undefined ? '样本不足' : p.value
          return `${p.marker}${p.seriesName}：${v}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: props.showLegend
      ? { top: 0, right: 4, icon: 'roundRect', itemWidth: 8, itemHeight: 8, textStyle: { color: '#7d8da3', fontSize: 11 } }
      : { show: false },
    grid: { left: 8, right: 8, top: props.showLegend ? 30 : 14, bottom: 4, containLabel: true },
    xAxis: {
      type: 'category',
      data: props.categories,
      boundaryGap: props.series.some(s => s.type === 'bar'),
      axisLine: { lineStyle: { color: '#e4ebf5' } },
      axisTick: { show: false },
      axisLabel: { color: '#8494a9', fontSize: 11, margin: 10 }
    },
    yAxis: [
      {
        type: 'value',
        name: props.yName,
        nameTextStyle: { color: '#a3b0c2', fontSize: 11, padding: [0, 0, 0, 4] },
        splitLine: { lineStyle: { color: '#f0f4f9' } },
        axisLabel: { color: '#8494a9', fontSize: 11 }
      },
      {
        type: 'value',
        name: props.y2Name,
        show: props.series.some(s => s.axis === 1),
        nameTextStyle: { color: '#a3b0c2', fontSize: 11 },
        splitLine: { show: false },
        axisLabel: { color: '#8494a9', fontSize: 11 }
      }
    ],
    series: props.series.map((s, i) => ({
      name: s.name,
      type: s.type ?? 'line',
      data: s.data,
      yAxisIndex: s.axis ?? 0,
      smooth: s.smooth ?? true,
      symbol: 'circle',
      symbolSize: 5,
      showSymbol: false,
      barWidth: s.type === 'bar' ? barWidthPx.value : undefined,
      itemStyle: {
        color: s.color ?? PALETTE[i % PALETTE.length],
        borderRadius: s.type === 'bar' ? [3, 3, 0, 0] : 0
      },
      lineStyle: {
        width: 2,
        type: s.dashed ? 'dashed' : 'solid',
        color: s.color ?? PALETTE[i % PALETTE.length]
      },
      areaStyle: s.area
        ? {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: `${s.color ?? PALETTE[i % PALETTE.length]}33` },
              { offset: 1, color: `${s.color ?? PALETTE[i % PALETTE.length]}00` }
            ])
          }
        : undefined,
      emphasis: { focus: 'series' }
    })),
    graphic: hasData ? [] : props.loading ? [] : [{
      type: 'text',
      left: 'center',
      top: 'middle',
      style: { text: '暂无数据', fill: '#a8b6c8', fontSize: 13 }
    }]
  }, true)
}

onMounted(async () => {
  await nextTick()
  render()
  if (el.value) {
    observer = new ResizeObserver(() => chart?.resize())
    observer.observe(el.value)
  }
})

watch(() => [props.categories, props.series, props.loading], () => render(), { deep: true })

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="chart-wrap" :class="{ 'is-loading': showPlaceholder }">
    <div ref="el" class="chart" :style="{ height: `${height}px` }" />
  </div>
</template>

<style scoped>
.chart { width: 100%; }

/* 首次加载时的占位：淡入淡出，避免图表区域出现一段空白或「暂无数据」 */
.chart-wrap { position: relative; }
.chart-wrap.is-loading::after {
  content: ''; position: absolute; inset: 6px; border-radius: 8px;
  background: linear-gradient(90deg, #f4f7fb, #eaeff7, #f4f7fb);
  background-size: 200% 100%; animation: chart-shine 1.4s linear infinite;
}
@keyframes chart-shine { from { background-position: 200% 0; } to { background-position: -200% 0; } }
</style>
