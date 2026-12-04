<script setup lang="ts">
import { computed } from 'vue'

/** 排行条：纯 CSS 实现，避免为一列条形图再挂一个图表实例。 */
const props = withDefaults(defineProps<{
  items: Array<{ name: string; count: number; share?: number }>
  color?: string
  max?: number | null
  showShare?: boolean
  unit?: string
}>(), {
  color: '#1f5fd4',
  max: null,
  showShare: true,
  unit: '次'
})

const peak = computed(() => {
  if (props.max && props.max > 0) return props.max
  return props.items.reduce((m, i) => Math.max(m, i.count), 1)
})
</script>

<template>
  <ul class="rank">
    <li v-for="(item, idx) in items" :key="item.name" class="rank-item">
      <span class="rank-index" :class="{ top: idx < 3 }">{{ idx + 1 }}</span>
      <div class="rank-main">
        <div class="rank-line">
          <span class="rank-name" :title="item.name">{{ item.name }}</span>
          <span class="rank-value num">
            {{ item.count.toLocaleString('zh-CN') }}<i>{{ unit }}</i>
            <em v-if="showShare && item.share !== undefined">{{ item.share }}%</em>
          </span>
        </div>
        <div class="rank-track">
          <div class="rank-fill" :style="{ width: `${Math.max(3, (item.count / peak) * 100)}%`, background: color }" />
        </div>
      </div>
    </li>
    <li v-if="!items.length" class="rank-empty">暂无数据</li>
  </ul>
</template>

<style scoped>
.rank { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 11px; }
.rank-item { display: flex; gap: 10px; align-items: flex-start; }
.rank-index {
  width: 17px; height: 17px; border-radius: 5px; background: #f0f3f9; color: var(--text-3);
  font-size: 10.5px; display: inline-flex; align-items: center; justify-content: center;
  flex-shrink: 0; margin-top: 2px;
}
.rank-index.top { background: var(--brand-050); color: var(--brand); font-weight: 600; }
.rank-main { flex: 1; min-width: 0; }
.rank-line { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; }
.rank-name { font-size: 12.5px; color: var(--text-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.rank-value { font-size: 12px; color: var(--text); white-space: nowrap; }
.rank-value i { font-style: normal; font-size: 10.5px; color: var(--text-3); margin-left: 2px; }
.rank-value em { font-style: normal; font-size: 10.5px; color: var(--text-3); margin-left: 6px; }
.rank-track { margin-top: 5px; height: 5px; border-radius: 3px; background: #f2f5fa; overflow: hidden; }
.rank-fill { height: 100%; border-radius: 3px; opacity: 0.85; transition: width 0.4s ease; }
.rank-empty { color: var(--text-3); font-size: 12.5px; padding: 12px 0; text-align: center; }
</style>
