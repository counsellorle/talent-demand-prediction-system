<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch, nextTick } from 'vue'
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
}>(), {
  height: 260,
  yName: '',
  y2Name: '',
  showLegend: true,
  barWidth: 14
})

const el = ref<HTMLDivElement | null>(null)
let chart: ECharts | null = null
let observer: ResizeObserver | null = null

const PALETTE = ['#1f5fd4', '#0f9d68', '#e08a1e', '#6a5acd', '#1a8fa8']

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
      barWidth: s.type === 'bar' ? props.barWidth : undefined,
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
    graphic: hasData ? [] : [{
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

watch(() => [props.categories, props.series], () => render(), { deep: true })

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div ref="el" class="chart" :style="{ height: `${height}px` }" />
</template>

<style scoped>
.chart { width: 100%; }
</style>
