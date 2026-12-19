<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  topicApi, parseTopicDrafts,
  type TopicDraft, type TopicItem,
} from '../api/modules/topic'
import { openTaskStream } from '../api/sse'

const router = useRouter()
const message = useMessage()

// ---------------- 生成区（关键词 + 粘贴素材 → SSE 流式 → 选题卡片） ----------------
const keyword = ref('')
const material = ref('')
const generating = ref(false)
const phaseLabel = ref('')
const noHot = ref(false)
const rawText = ref('')
const drafts = ref<TopicDraft[]>([])
const runId = ref<number | null>(null)
const savedIdx = ref<Set<number>>(new Set())
const parseError = ref('')

function generate() {
  if (!keyword.value.trim()) {
    message.warning('先输入赛道关键词')
    return
  }
  rawText.value = ''
  drafts.value = []
  savedIdx.value = new Set()
  parseError.value = ''
  noHot.value = false
  generating.value = true
  phaseLabel.value = '思考中'

  const instruction = material.value.trim()
    ? `赛道关键词：${keyword.value.trim()}；热点素材：${material.value.trim()}`
    : `赛道关键词：${keyword.value.trim()}`

  openTaskStream(
    '/api/agents/planner/run',
    { instruction, manuscriptId: null },
    (event, data) => {
      let payload: Record<string, unknown> = {}
      try {
        payload = JSON.parse(data)
      } catch {
        return
      }
      if (event === 'NOTICE') {
        noHot.value = String(payload.kind ?? '') === 'NO_HOT'
      } else if (event === 'STAGE') {
        phaseLabel.value = payload.stage === 'GENERATING' ? '生成中' : '思考中'
      } else if (event === 'DELTA') {
        rawText.value += String(payload.text)
      } else if (event === 'DONE') {
        runId.value = Number(payload.runId)
        try {
          drafts.value = parseTopicDrafts(rawText.value)
        } catch (e) {
          parseError.value = e instanceof Error ? e.message : '解析失败'
        }
        generating.value = false
        phaseLabel.value = ''
      } else if (event === 'ERROR') {
        generating.value = false
        phaseLabel.value = ''
        message.error(String(payload.msg ?? '生成失败'))
      }
    },
  )
}

async function saveDraft(draft: TopicDraft, idx: number) {
  if (!runId.value) return
  await topicApi.saveFromAgent(runId.value, [draft])
  savedIdx.value.add(idx)
  message.success('已保存入库')
  await loadLibrary()
}

// ---------------- 选题库（状态与关键词筛选 + 采纳/放弃） ----------------
const libraryLoading = ref(false)
const libraryStatus = ref<string | null>(null)
const libraryKeyword = ref('')
const libraryRows = ref<TopicItem[]>([])
const libraryTotal = ref(0)

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '待写', value: 'TODO' },
  { label: '已写', value: 'WRITEN' },
  { label: '放弃', value: 'ABANDONED' },
]


const statusLabel: Record<string, string> = {
  TODO: '待写',
  WRITEN: '已写',
  ABANDONED: '放弃',
}

const sourceLabel: Record<string, string> = {
  AGENT: 'Agent 生成',
  MANUAL: '手动录入',
}

async function loadLibrary() {
  libraryLoading.value = true
  try {
    const result = await topicApi.list({
      status: libraryStatus.value || undefined,
      keyword: libraryKeyword.value || undefined,
      page: 0,
      size: 50,
    })
    libraryRows.value = result.content
    libraryTotal.value = result.totalElements
  } finally {
    libraryLoading.value = false
  }
}

async function markAbandoned(item: TopicItem) {
  await topicApi.updateStatus(item.id, 'ABANDONED')
  message.success('已标记放弃')
  await loadLibrary()
}

async function adopt(item: TopicItem) {
  const updated = await topicApi.adopt(item.id)
  message.success('已采纳，跳转编辑器')
  if (updated.adoptedManuscriptId) {
    router.push(`/manuscripts/${updated.adoptedManuscriptId}`)
  }
  await loadLibrary()
}

const libraryFiltered = computed(() =>
  libraryRows.value.filter(item => item.status !== 'ABANDONED' || showAbandoned.value),
)
const showAbandoned = ref(true)

onMounted(loadLibrary)
</script>

<template>
  <div class="page">
    <!-- 生成区 -->
    <section class="generate-card">
      <div class="generate-inputs">
        <input
          v-model="keyword"
          class="kw-input"
          placeholder="赛道关键词，如：Java 新手学习"
          :disabled="generating"
          @keyup.enter="generate"
        />
        <textarea
          v-model="material"
          class="material-input"
          rows="2"
          placeholder="粘贴热点素材（可选）——作为近期热点摘要引用"
          :disabled="generating"
        />
      </div>
      <div class="generate-actions">
        <span v-if="phaseLabel" class="phase">{{ phaseLabel }}</span>
        <span v-if="noHot" class="no-hot">本次未包含实时热点</span>
        <span class="spacer" />
        <button
          class="btn primary"
          :disabled="generating || !keyword.trim()"
          @click="generate"
        >{{ generating ? '生成中' : '生成选题' }}</button>
      </div>

      <div v-if="generating" class="raw-stream">{{ rawText }}<span class="cursor">▍</span></div>

      <div v-if="parseError" class="parse-error">{{ parseError }}</div>

      <div v-if="drafts.length" class="draft-grid">
        <div
          v-for="(draft, idx) in drafts"
          :key="idx"
          class="draft-card"
        >
          <div class="draft-name">{{ draft.name }}</div>
          <div class="draft-line" v-if="draft.targetAudience">👥 {{ draft.targetAudience }}</div>
          <div class="draft-line" v-if="draft.angle">🎯 {{ draft.angle }}</div>
          <div class="draft-line dim" v-if="draft.differentiation">✨ {{ draft.differentiation }}</div>
          <button
            class="btn save"
            :disabled="savedIdx.has(idx)"
            @click="saveDraft(draft, idx)"
          >{{ savedIdx.has(idx) ? '已入库' : '保存入库' }}</button>
        </div>
      </div>
    </section>

    <!-- 选题库 -->
    <section class="library">
      <div class="library-toolbar">
        <h2 class="section-title">选题库</h2>
        <span class="library-count">{{ libraryTotal }} 条</span>
        <span class="spacer" />
        <input
          v-model="libraryKeyword"
          class="kw-input small"
          placeholder="关键词筛选"
          @keyup.enter="loadLibrary"
        />
        <select v-model="libraryStatus" class="status-select" @change="loadLibrary">
          <option v-for="o in statusOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
        </select>
      </div>

      <div v-if="!libraryRows.length && !libraryLoading" class="library-empty">
        选题库为空——在上方生成并保存入库
      </div>

      <div class="library-grid">
        <div v-for="item in libraryFiltered" :key="item.id" class="topic-card">
          <div class="topic-head">
            <span class="topic-name">{{ item.name }}</span>
            <span
              class="topic-status"
              :style="{ color: `var(--ink-${item.status === 'WRITEN' ? 'success' : item.status === 'ABANDONED' ? 'tertiary' : 'primary'})` }"
            >{{ statusLabel[item.status] ?? item.status }}</span>
          </div>
          <div class="topic-meta">
            <span>{{ sourceLabel[item.source] ?? item.source }}</span>
            <span v-if="item.hotTopicsUsed === false" style="margin-left: 8px;">未含实时热点</span>
            <span v-if="item.targetAudience" style="margin-left: 8px;">{{ item.targetAudience }}</span>
          </div>
          <div class="topic-line" v-if="item.angle">{{ item.angle }}</div>
          <div class="topic-actions">
            <span class="spacer" />
            <button
              v-if="item.status !== 'ABANDONED' && item.status !== 'WRITEN'"
              class="btn tiny"
              @click="markAbandoned(item)"
            >放弃</button>
            <button
              v-if="item.status === 'TODO' && !item.adoptedManuscriptId"
              class="btn primary tiny"
              @click="adopt(item)"
            >采纳创建稿件</button>
            <a
              v-else-if="item.adoptedManuscriptId"
              class="topic-link"
              @click="router.push(`/manuscripts/${item.adoptedManuscriptId}`)"
            >查看稿件 →</a>
          </div>
        </div>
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
  gap: 24px;
}

.generate-card,
.library {
  background: #fff;
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.06);
}

.generate-inputs {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 12px;
}

.kw-input {
  padding: 10px 14px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 13px;
  outline: none;
  transition: border-color 0.2s;
}

.kw-input:focus {
  border-color: #3370ff;
}

.kw-input.small {
  padding: 6px 10px;
  width: 180px;
  font-size: 12px;
}

.material-input {
  width: 100%;
  padding: 10px 14px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.6;
  resize: vertical;
  outline: none;
  color: #64748b;
}

.material-input:focus {
  border-color: #3370ff;
}

.generate-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.phase {
  font-size: 12px;
  color: #3370ff;
}

.phase::before {
  content: '';
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
  margin-right: 6px;
  animation: pulse 1.2s ease-in-out infinite;
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}

.no-hot {
  font-size: 12px;
  color: #f59e0b;
}

.spacer {
  flex: 1;
}

.btn {
  border: none;
  border-radius: 8px;
  padding: 7px 18px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.btn.primary {
  background: #3370ff;
  color: #fff;
}

.btn.primary:hover:not(:disabled) {
  background: #2657c9;
}

.btn.primary:disabled {
  background: #c3d3f7;
  cursor: not-allowed;
}

.btn.tiny {
  padding: 4px 12px;
  font-size: 12px;
  background: transparent;
  color: #64748b;
}

.btn.tiny:hover {
  background: #f1f5f9;
}

.btn.save {
  width: 100%;
  margin-top: 10px;
  background: #f0f5ff;
  color: #3370ff;
  font-weight: 600;
}

.btn.save:disabled {
  background: #eef2f6;
  color: #94a3b8;
  cursor: default;
}

.raw-stream {
  padding: 14px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #e9edf2;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
  color: #64748b;
  max-height: 180px;
  overflow-y: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.cursor {
  color: #3370ff;
  animation: blink 0.9s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.parse-error {
  padding: 8px 12px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12px;
}

.draft-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
  margin-top: 14px;
}

.draft-card {
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 16px;
  animation: fade-up 0.35s ease;
}

@keyframes fade-up {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.draft-name {
  font-size: 14px;
  font-weight: 600;
  color: #1f2d3d;
  margin-bottom: 8px;
}

.draft-line {
  font-size: 12px;
  color: #475569;
  line-height: 1.7;
  margin-bottom: 4px;
}

.draft-line.dim {
  color: #94a3b8;
}

.library-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.section-title {
  font-size: 15px;
  font-weight: 700;
  color: #1f2d3d;
  margin: 0;
}

.library-count {
  font-size: 12px;
  color: #94a3b8;
}

.status-select {
  padding: 6px 10px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 12px;
  outline: none;
}

.library-empty {
  padding: 40px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}

.library-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 12px;
}

.topic-card {
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 16px;
  transition: box-shadow 0.2s;
}

.topic-card:hover {
  box-shadow: 0 4px 12px rgba(16, 24, 40, 0.08);
}

.topic-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.topic-name {
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.topic-status {
  font-size: 12px;
  white-space: nowrap;
}

.topic-meta {
  font-size: 11px;
  color: #94a3b8;
  margin-bottom: 6px;
}

.topic-line {
  font-size: 12px;
  color: #475569;
  line-height: 1.6;
  margin-bottom: 4px;
}

.topic-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}

.topic-link {
  font-size: 12px;
  color: #3370ff;
  cursor: pointer;
}
</style>