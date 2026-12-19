<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useEventStore } from '../../stores/event'

/** 预算横幅（任务 M4-8，H-3/拍板#7）：SSE BUDGET 事件驱动，黄色 80%/红色 100% */
const eventStore = useEventStore()

const budgetLevel = computed(() => eventStore.budgetLevel)
const budgetPercent = computed(() => eventStore.budgetPercent)

onMounted(() => {
  eventStore.subscribe('BUDGET', (frame: { payload: Record<string, unknown> }) => {
    eventStore.budgetLevel = String(frame.payload.level ?? 'NONE')
    eventStore.budgetPercent = Number(frame.payload.percent ?? 0)
  })
})
</script>

<template>
  <div
    v-if="budgetLevel === 'YELLOW' || budgetLevel === 'RED'"
    class="budget-banner"
    :class="budgetLevel.toLowerCase()"
  >
    {{ budgetLevel === 'RED'
      ? `本月预算已用尽（${budgetPercent}%），继续调用将产生超出预算的成本`
      : `本月预算已使用 ${budgetPercent}%，请注意控制调用频率` }}
  </div>
</template>

<style scoped>
.budget-banner {
  padding: 8px 20px;
  font-size: 13px;
  text-align: center;
}

.budget-banner.yellow {
  background: #fffbeb;
  color: #92400e;
  border-bottom: 1px solid #fde68a;
}

.budget-banner.red {
  background: #fef2f2;
  color: #991b1b;
  border-bottom: 1px solid #fecaca;
}
</style>