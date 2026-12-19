<script setup lang="ts">
import { computed, ref } from 'vue'
import { NEmpty, NSpin, NTab, NTabs, useMessage } from 'naive-ui'
import { agentApi, parseReport, type ReviewReport } from '../../api/modules/agent'
import WriterStreamPanel from './WriterStreamPanel.vue'
import ReviewReportPanel from './ReviewReportPanel.vue'

const props = defineProps<{ show: boolean; manuscriptId: number }>()
const emit = defineEmits<{ 'update:show': [boolean]; applied: [] }>()

const message = useMessage()
const activeTab = ref('writer')
const reviewing = ref(false)
const report = ref<ReviewReport | null>(null)

const drawerVisible = computed({
  get: () => props.show,
  set: value => emit('update:show', value),
})

async function startReview() {
  reviewing.value = true
  report.value = null
  try {
    const result = await agentApi.submitReview(props.manuscriptId)
    report.value = parseReport(result.content)
    emit('applied')
  } finally {
    reviewing.value = false
  }
}

function onApplied() {
  message.success('已写入稿件')
  emit('applied')
}
</script>

<template>
  <n-drawer v-model:show="drawerVisible" :width="480" placement="right">
    <n-drawer-content title="AI 助手" :bordered="false" body-content-style="padding: 20px 24px;">
      <n-tabs type="segment" size="small" v-model:value="activeTab">
        <n-tab name="writer" tab="写稿">
          <WriterStreamPanel
            v-if="show"
            :key="manuscriptId"
            :manuscript-id="manuscriptId"
            @applied="onApplied"
          />
        </n-tab>
        <n-tab name="review" tab="审稿">
          <div class="review-section">
            <button
              class="review-btn"
              :disabled="reviewing"
              @click="startReview"
            >{{ reviewing ? '审稿中' : '开始审稿' }}</button>

            <div v-if="reviewing" class="review-loading">
              <n-spin size="small" />
            </div>

            <ReviewReportPanel v-else-if="report" :report="report" />
            <n-empty v-else description="提交后生成审稿报告" />
          </div>
        </n-tab>
      </n-tabs>
    </n-drawer-content>
  </n-drawer>
</template>

<style scoped>
.review-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.review-btn {
  border: none;
  border-radius: 8px;
  padding: 9px 0;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  background: #3370ff;
  color: #fff;
  transition: background 0.2s;
}

.review-btn:hover:not(:disabled) {
  background: #2657c9;
}

.review-btn:disabled {
  background: #c3d3f7;
  cursor: not-allowed;
}

.review-loading {
  display: flex;
  justify-content: center;
  padding: 32px 0;
}
</style>