<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { pipelineApi, type PipelineRunItem, type PipelineStepItem } from '../api/modules/ops'
import { useEventStore } from '../stores/event'

const eventStore = useEventStore()
const currentRun = ref<PipelineRunItem | null>(null)
const steps = ref<PipelineStepItem[]>([])
const running = ref(false)
const history = ref<PipelineRunItem[]>([])

const stepLabels: Record<string, string> = {
  PLANNER: '选题策划',
  WRITER: '写手生成',
  EDITOR: '编辑部审稿',
}

const stepColor: Record<string, string> = {
  PENDING: '#cbd5e1',
  RUNNING: '#3370ff',
  DONE: '#10b981',
  FAILED: '#ef4444',
  INTERRUPTED: '#f59e0b',
  SKIPPED: '#94a3b8',
}

const stepLabelsByOrder = computed(() =>
  steps.value.map(s => ({ ...s, label: stepLabels[s.stepType] ?? s.stepType })),
)

async function loadCurrent() {
  const runs = await pipelineApi.list()
  const active = runs.find(r => r.status === 'RUNNING' || r.status === 'INTERRUPTED')
  if (active) {
    currentRun.value = active
    const detail = await pipelineApi.detail(active.id)
    steps.value = detail.steps
    running.value = active.status === 'RUNNING'
  } else {
    currentRun.value = null
    steps.value = []
    running.value = false
  }
}

async function loadHistory() {
  history.value = (await pipelineApi.list()).slice(0, 10)
}

async function start() {
  await pipelineApi.start({ keyword: 'Spring Boot 学习' })
  await loadCurrent()
}

async function interrupt() {
  if (currentRun.value) await pipelineApi.interrupt(currentRun.value.id)
  await loadCurrent()
}

async function resume() {
  if (currentRun.value) await pipelineApi.resume(currentRun.value.id)
  await loadCurrent()
}

// SSE 驱动实时刷新（AgentRunEvent 含 PIPELINE 状态）
let unsubscribe: (() => void) | undefined
onMounted(async () => {
  await loadCurrent()
  await loadHistory()
  unsubscribe = eventStore.subscribe('*', frame => {
    if (frame.type === 'AGENT_RUN') loadCurrent()
  })
})
onUnmounted(() => unsubscribe?.())
</script>

<template>
  <div class="page">
    <section class="card">
      <div class="pipeline-row">
        <div
          v-for="step in stepLabelsByOrder"
          :key="step.id"
          class="step-card"
          :style="{ borderColor: stepColor[step.status] }"
        >
          <span class="step-order">{{ step.stepOrder }}</span>
          <span class="step-label">{{ step.label }}</span>
          <span class="step-status" :style="{ color: stepColor[step.status] }">
            {{ step.status }}
          </span>
          <span v-if="step.durationMs" class="step-duration">{{ step.durationMs }}ms</span>
        </div>
        <div v-if="!steps.length" class="no-pipeline">没有进行中的流水线</div>
      </div>
      <div class="pipeline-actions">
        <button class="btn primary" :disabled="running" @click="start">触发完整流水线</button>
        <button v-if="running" class="btn warn" @click="interrupt">中断</button>
        <button
          v-if="currentRun?.status === 'INTERRUPTED'"
          class="btn resume"
          @click="resume"
        >恢复</button>
      </div>
    </section>

    <section class="card">
      <h2 class="section-title">历史运行</h2>
      <div v-for="run in history" :key="run.id" class="history-row">
        <span>#{{ run.id }}</span>
        <span :class="run.status.toLowerCase()">{{ run.status }}</span>
        <span>{{ new Date(run.startedAt).toLocaleString('zh-CN', { hour12: false }) }}</span>
        <span v-if="run.interruptedReason" style="color: #f59e0b;">{{ run.interruptedReason }}</span>
      </div>
    </section>
  </div>
</template>

<script lang="ts">
export default {}
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card {
  background: #fff;
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.06);
}

.pipeline-row {
  display: flex;
  gap: 12px;
}

.step-card {
  flex: 1;
  border: 1px solid #e9edf2;
  border-top: 3px solid #e9edf2;
  border-radius: 12px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.step-order {
  font-size: 11px;
  color: #94a3b8;
}

.step-label {
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.step-status {
  font-size: 12px;
}

.step-duration {
  font-size: 11px;
  color: #94a3b8;
}

.no-pipeline {
  flex: 1;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
  padding: 20px 0;
}

.pipeline-actions {
  display: flex;
  gap: 10px;
  margin-top: 14px;
}

.btn {
  border: none;
  border-radius: 8px;
  padding: 8px 18px;
  font-size: 13px;
  cursor: pointer;
}

.btn.primary {
  background: #3370ff;
  color: #fff;
}

.btn.primary:disabled {
  background: #c3d3f7;
  cursor: not-allowed;
}

.btn.warn {
  background: #f59e0b;
  color: #fff;
}

.btn.resume {
  background: #10b981;
  color: #fff;
}

.section-title {
  font-size: 15px;
  font-weight: 700;
  color: #1f2d3d;
  margin: 0 0 10px;
}

.history-row {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: #475569;
  padding: 6px 0;
  border-bottom: 1px solid #f1f5f9;
}

.history-row .done {
  color: #10b981;
}

.history-row .interrupted {
  color: #f59e0b;
}

.history-row .failed {
  color: #ef4444;
}
</style>