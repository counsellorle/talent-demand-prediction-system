<script setup lang="ts">
import { computed } from 'vue'
import AppIcon from './AppIcon.vue'

/** 指标卡：与原型一致（标签 + 右上角图标 + 大数值 + 环比 + 底部说明/进度）。 */
const props = withDefaults(defineProps<{
  label: string
  value: string | number | null | undefined
  unit?: string
  delta?: number | null
  deltaLabel?: string
  note?: string
  icon?: string
  tone?: 'blue' | 'green' | 'violet' | 'orange'
  progress?: number | null
  loading?: boolean
}>(), {
  unit: '',
  delta: null,
  deltaLabel: '较上期',
  note: '',
  icon: 'overview',
  tone: 'blue',
  progress: null,
  loading: false
})

const display = computed(() => {
  if (props.value === null || props.value === undefined || props.value === '') return '—'
  if (typeof props.value === 'number') return props.value.toLocaleString('zh-CN')
  return props.value
})

const deltaText = computed(() => {
  if (props.delta === null || props.delta === undefined) return ''
  const sign = props.delta > 0 ? '+' : ''
  return `${sign}${props.delta}%`
})
</script>

<template>
  <div class="stat" :class="`tone-${tone}`">
    <div class="stat-head">
      <span class="stat-label">{{ label }}</span>
      <span class="stat-icon"><AppIcon :name="icon" :size="16" /></span>
    </div>

    <div v-if="loading" class="skeleton" />
    <div v-else class="stat-value-row">
      <span class="stat-value num">{{ display }}</span>
      <span v-if="unit" class="stat-unit">{{ unit }}</span>
    </div>

    <div class="stat-foot">
      <span v-if="deltaText" class="delta" :class="delta! >= 0 ? 'up' : 'down'">
        {{ delta! >= 0 ? '▲' : '▼' }} {{ deltaText }}
      </span>
      <span v-if="deltaText" class="delta-label">{{ deltaLabel }}</span>
      <span v-if="note" class="note">{{ note }}</span>
    </div>

    <div v-if="progress !== null && progress !== undefined" class="progress">
      <div class="progress-fill" :style="{ width: `${Math.max(0, Math.min(100, progress))}%` }" />
    </div>
  </div>
</template>

<style scoped>
.stat {
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px 16px 13px;
  box-shadow: var(--shadow);
  min-height: 116px;
  display: flex;
  flex-direction: column;
}
.stat-head { display: flex; align-items: center; justify-content: space-between; }
.stat-label { font-size: 12.5px; color: var(--text-2); }
.stat-icon {
  width: 26px; height: 26px; border-radius: 7px; display: inline-flex;
  align-items: center; justify-content: center;
}
.tone-blue .stat-icon { background: var(--brand-050); color: var(--brand); }
.tone-green .stat-icon { background: var(--green-soft); color: var(--green); }
.tone-violet .stat-icon { background: var(--violet-soft); color: var(--violet); }
.tone-orange .stat-icon { background: var(--orange-soft); color: var(--orange); }

.stat-value-row { display: flex; align-items: baseline; gap: 4px; margin-top: 8px; }
.stat-value { font-size: 27px; font-weight: 600; letter-spacing: -0.6px; line-height: 1.1; }
.stat-unit { font-size: 12.5px; color: var(--text-3); }

.stat-foot { margin-top: 8px; display: flex; align-items: center; gap: 6px; flex-wrap: wrap; min-height: 18px; }
.delta { font-size: 12px; font-weight: 500; }
.delta.up { color: var(--green); }
.delta.down { color: var(--red); }
.delta-label { font-size: 11.5px; color: var(--text-3); }
.note { font-size: 11.5px; color: var(--text-3); }

.progress { margin-top: 8px; height: 4px; border-radius: 2px; background: #eef2f8; overflow: hidden; }
.progress-fill { height: 100%; border-radius: 2px; background: var(--brand); }
.tone-green .progress-fill { background: var(--green); }

.skeleton { height: 30px; margin-top: 10px; border-radius: 6px; background: linear-gradient(90deg, #f1f4f9, #e7ecf4, #f1f4f9); background-size: 200% 100%; animation: shine 1.3s linear infinite; }
@keyframes shine { from { background-position: 200% 0; } to { background-position: -200% 0; } }
</style>
