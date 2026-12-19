<script setup lang="ts">
import { computed } from 'vue'
import type { ReviewReport, ReviewReportItem } from '../../api/modules/agent'
import { designTokens } from '../../theme'

const props = defineProps<{ report: ReviewReport }>()

const verdictMeta = computed(() =>
  props.report.verdict === 'FINAL_REVIEW'
    ? { label: '通过终审', color: designTokens.success }
    : { label: '需修改', color: designTokens.warning },
)

const conclusionColor: Record<string, string> = {
  PASS: designTokens.success,
  WARN: designTokens.warning,
  FAIL: designTokens.error,
  INACTIVE: '#cbd5e1',
  FAILED: '#94a3b8',
}

const conclusionLabel: Record<string, string> = {
  PASS: '通过',
  WARN: '提醒',
  FAIL: '不通过',
  INACTIVE: '未启用',
  FAILED: '执行失败',
}

const ruleLabels: Record<string, string> = {
  EmojiDensityRule: 'emoji 密度',
  TagComplianceRule: '标签合规',
  LengthRule: '篇幅',
  PlatformKeywordRule: '平台合规',
  FactualityRule: '技术事实性',
  ColloquialRule: '口语化',
  TitleHookRule: '标题钩子',
  TagRelevanceRule: '标签相关性',
  StyleMatchRule: '风格一致性',
}

function ruleName(id: string): string {
  return ruleLabels[id] ?? id
}

function itemsByGroup(): ReviewReportItem[] {
  return props.report.items
}
</script>

<template>
  <div class="report">
    <div class="verdict-row">
      <span class="verdict-badge" :style="{ background: verdictMeta.color }">
        {{ verdictMeta.label }}
      </span>
      <span class="duration">{{ (report.durationMs / 1000).toFixed(1) }}s</span>
    </div>

    <div
      v-for="item in itemsByGroup()"
      :key="item.ruleId"
      class="item"
      :style="{ borderLeftColor: conclusionColor[item.conclusion] }"
    >
      <div class="item-head">
        <span class="rule-name">{{ ruleName(item.ruleId) }}</span>
        <span
          class="conclusion"
          :style="{ color: conclusionColor[item.conclusion] }"
        >{{ conclusionLabel[item.conclusion] }}</span>
      </div>
      <div class="problem">{{ item.problem }}</div>
      <div v-if="item.suggestion !== '-'" class="suggestion">→ {{ item.suggestion }}</div>
    </div>
  </div>
</template>

<style scoped>
.report {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.verdict-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.verdict-badge {
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  padding: 5px 14px;
  border-radius: 999px;
}

.duration {
  font-size: 12px;
  color: #94a3b8;
}

.item {
  border-left: 3px solid #e9edf2;
  padding: 8px 0 8px 14px;
}

.item-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 4px;
}

.rule-name {
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.conclusion {
  font-size: 12px;
}

.problem {
  font-size: 12px;
  line-height: 1.7;
  color: #334155;
  white-space: pre-wrap;
}

.suggestion {
  font-size: 12px;
  line-height: 1.7;
  color: #94a3b8;
  margin-top: 2px;
}
</style>