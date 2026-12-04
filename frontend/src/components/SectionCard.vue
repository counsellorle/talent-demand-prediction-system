<script setup lang="ts">
/** 区块卡片：统一标题行（标题 + 副标题 + 右侧操作槽）与内容留白。 */
withDefaults(defineProps<{
  title: string
  subtitle?: string
  padded?: boolean
  dense?: boolean
}>(), {
  subtitle: '',
  padded: true,
  dense: false
})
</script>

<template>
  <section class="section">
    <header class="section-head">
      <div class="section-title-wrap">
        <span class="section-title">{{ title }}</span>
        <span v-if="subtitle" class="section-sub">{{ subtitle }}</span>
      </div>
      <div class="section-actions"><slot name="actions" /></div>
    </header>
    <div class="section-body" :class="{ padded, dense }">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.section {
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow);
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.section-head {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 14px 16px 12px;
  border-bottom: 1px solid var(--border);
}
.section-title-wrap { display: flex; align-items: baseline; gap: 8px; min-width: 0; }
.section-title { font-size: 14px; font-weight: 600; color: var(--text); white-space: nowrap; }
.section-sub { font-size: 11.5px; color: var(--text-3); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.section-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.section-body { flex: 1; min-width: 0; }
.section-body.padded { padding: 16px; }
.section-body.dense { padding: 0; }
</style>
