<script setup lang="ts">
import WriterStreamPanel from './WriterStreamPanel.vue'
defineProps<{ show: boolean; manuscriptId: number; sourceText: string }>()
const emit = defineEmits<{ 'update:show': [boolean]; applied: [] }>()
</script>

<template>
  <n-drawer :show="show" :width="'min(490px, 100vw)'" @update:show="emit('update:show', $event)">
    <n-drawer-content title="砚生 · 执笔" closable>
      <WriterStreamPanel v-if="show" :key="manuscriptId" :manuscript-id="manuscriptId" :source-text="sourceText" @applied="emit('applied')" />
    </n-drawer-content>
  </n-drawer>
</template>
