<script setup lang="ts">
/** 页头：标题 + 副标题 + 右侧操作区（与原型每页顶部一致）。 */
defineProps<{ title: string; subtitle?: string }>()
</script>

<template>
  <div class="page-header">
    <div class="page-header-text">
      <h1 class="page-title">{{ title }}</h1>
      <p v-if="subtitle" class="page-sub">{{ subtitle }}</p>
      <slot name="meta" />
    </div>
    <div class="page-header-actions"><slot name="actions" /></div>
  </div>
</template>

<style scoped>
.page-header {
  display: flex; align-items: flex-start; justify-content: space-between;
  gap: 20px 16px; margin-bottom: 16px; flex-wrap: wrap;
}
.page-header-text { min-width: 0; flex: 1 1 320px; }
.page-header-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; padding-top: 2px; flex-wrap: wrap; }

/* 窄屏：操作区换到标题下方并左对齐，避免和标题挤在同一行被压缩 */
@media (max-width: 760px) {
  .page-header { gap: 12px; }
  .page-header-actions { flex: 1 1 100%; padding-top: 0; }
}
</style>
