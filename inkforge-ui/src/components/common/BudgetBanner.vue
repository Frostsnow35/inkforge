<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useEventStore } from '../../stores/event'
import InkIcon from '../icons/InkIcon.vue'

/** 预算横幅（任务 M4-8，H-3/拍板#7）：SSE BUDGET 事件驱动，黄色 80%/红色 100% */
const eventStore = useEventStore()

const budgetLevel = computed(() => eventStore.budgetLevel)
const budgetPercent = computed(() => eventStore.budgetPercent)
const fillPercent = computed(() => Math.min(Math.max(budgetPercent.value, 0), 100))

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
    <span class="budget-icon"><InkIcon name="alert" :size="16" /></span>
    <span class="budget-text">
      {{ budgetLevel === 'RED'
        ? '本月预算已用尽，继续调用将产生超出预算的成本'
        : '本月预算即将用完，请注意控制调用频率' }}
    </span>
    <span class="budget-track">
      <span class="budget-fill" :style="{ width: `${fillPercent}%` }" />
    </span>
    <span class="budget-percent">{{ budgetPercent }}%</span>
  </div>
</template>

<style scoped>
.budget-banner {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 22px;
  font-size: 13px;
  border-bottom: 1px solid transparent;
}

.budget-banner.yellow {
  background: linear-gradient(90deg, #fffbeb, #fef9e7);
  color: #92400e;
  border-bottom-color: #fde68a;
}

.budget-banner.red {
  background: linear-gradient(90deg, #fef2f2, #fff5f5);
  color: #991b1b;
  border-bottom-color: #fecaca;
}

.budget-icon {
  display: inline-flex;
  flex-shrink: 0;
  animation: budget-pulse 1.8s ease-in-out infinite;
}

@keyframes budget-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.45;
  }
}

.budget-text {
  white-space: nowrap;
}

.budget-track {
  flex: 0 1 220px;
  height: 6px;
  border-radius: 999px;
  background: rgba(146, 64, 14, 0.14);
  overflow: hidden;
  margin-left: auto;
}

.budget-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: currentColor;
  opacity: 0.7;
  transition: width 0.5s ease;
}

.budget-percent {
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
}
</style>