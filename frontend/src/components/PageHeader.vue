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
  gap: 20px; margin-bottom: 16px;
}
.page-header-text { min-width: 0; }
.page-header-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; padding-top: 2px; }
</style>
