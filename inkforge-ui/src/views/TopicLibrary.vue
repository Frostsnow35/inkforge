<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  topicApi, parseTopicDrafts,
  type TopicDraft, type TopicItem,
} from '../api/modules/topic'
import { openTaskStream } from '../api/sse'
import InkIcon from '../components/icons/InkIcon.vue'
import EmptyState from '../components/common/EmptyState.vue'

const router = useRouter()
const message = useMessage()
function useIdea(item: TopicItem) {
  const idea = [item.name, item.angle].filter(Boolean).join('：')
  const previous = sessionStorage.getItem('ink.idea')
  if (previous && previous !== idea && !window.confirm('替换书案上未开工的想法？')) return
  sessionStorage.setItem('ink.idea', idea)
  router.push('/')
}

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
    <div class="ink-page-head">
      <span class="ink-page-icon"><InkIcon name="topic" :size="24" /></span>
      <div class="ink-page-text">
        <span class="ink-page-title">选题库</span>

      </div>
    </div>

    <!-- 生成区 -->
    <section class="ink-card generate-card">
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
        >
          <InkIcon name="spark" :size="15" />
          {{ generating ? '生成中' : '生成选题' }}
        </button>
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
          <div class="draft-line" v-if="draft.targetAudience">
            <InkIcon name="memory" :size="13" /> {{ draft.targetAudience }}
          </div>
          <div class="draft-line" v-if="draft.angle">
            <InkIcon name="topic" :size="13" /> {{ draft.angle }}
          </div>
          <div class="draft-line dim" v-if="draft.differentiation">
            <InkIcon name="spark" :size="13" /> {{ draft.differentiation }}
          </div>
          <button
            class="btn save"
            :disabled="savedIdx.has(idx)"
            @click="saveDraft(draft, idx)"
          >{{ savedIdx.has(idx) ? '已入库' : '保存入库' }}</button>
        </div>
      </div>
    </section>

    <!-- 选题库 -->
    <section class="ink-card library">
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

      <EmptyState
        v-if="!libraryRows.length && !libraryLoading"
        title="选题库还空着"

      />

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
            >自己写</button>
            <button v-if="item.status === 'TODO' && !item.adoptedManuscriptId" class="btn primary tiny" @click="useIdea(item)">带到书案</button>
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
  padding: 20px 22px;
}

.generate-inputs {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 12px;
}

.kw-input {
  padding: 10px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 8px;
  font-size: 13px;
  outline: none;
  transition: border-color 0.2s;
}

.kw-input:focus {
  border-color: #356a72;
}

.kw-input.small {
  padding: 6px 10px;
  width: 180px;
  font-size: 12px;
}

.material-input {
  width: 100%;
  padding: 10px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.6;
  resize: vertical;
  outline: none;
  color: #64748b;
}

.material-input:focus {
  border-color: #356a72;
}

.generate-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.phase {
  font-size: 12px;
  color: #356a72;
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
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 18px;
  font-size: 13px;
  font-weight: 600;
  color: #fff6e9;
  background: linear-gradient(180deg, #c96652, #ab4638 58%, #8f3128);
  border: 1px solid #7f2e25;
  border-radius: 8px 11px 7px 12px / 11px 7px 12px 8px;
  box-shadow:
    0 3px 0 #7f2e25,
    0 7px 16px -8px rgba(143, 49, 40, 0.5);
  cursor: pointer;
  transition: transform 0.16s ease, filter 0.16s ease;
}

.btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.btn:active:not(:disabled) {
  transform: translateY(2px);
  box-shadow: 0 1px 0 #234a50;
}

.btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
  box-shadow: none;
}

.btn.tiny {
  padding: 4px 12px;
  font-size: 12px;
  color: #5c6b6f;
  background: transparent;
  border-color: transparent;
  border-radius: 8px;
  box-shadow: none;
}

.btn.tiny:hover:not(:disabled) {
  background: rgba(53, 106, 114, 0.08);
  color: #356a72;
}

.btn.save {
  width: 100%;
  margin-top: 10px;
  justify-content: center;
  color: #fff6e9;
  background: linear-gradient(180deg, #4a808a, #356a72 58%, #2b585f);
  border-color: #2b585f;
}

.btn.save:disabled {
  opacity: 0.55;
  cursor: default;
}

.raw-stream {
  padding: 14px;
  border-radius: 8px;
  background: rgba(247, 242, 231, 0.7);
  border: 1px solid var(--paper-line);
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
  color: #64748b;
  max-height: 180px;
  overflow-y: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.cursor {
  color: #356a72;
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
  position: relative;
  border: 1px solid #e8dbbd;
  border-radius: 3px 10px 4px 9px / 9px 4px 10px 3px;
  padding: 16px;
  background: linear-gradient(180deg, #fdf7e6, #faf0d6);
  box-shadow:
    0 3px 0 #e6d9bd,
    0 8px 14px -8px rgba(96, 78, 48, 0.26);
  transform: rotate(-0.4deg);
  animation: fade-up 0.35s ease;
}

.draft-card:nth-child(even) {
  transform: rotate(0.5deg);
}

/* 便签顶端的胶带 */
.draft-card::before {
  content: '';
  position: absolute;
  top: -8px;
  left: 50%;
  width: 64px;
  height: 16px;
  transform: translateX(-50%) rotate(-1deg);
  background: rgba(226, 205, 160, 0.6);
  border-left: 1px dashed rgba(160, 140, 100, 0.3);
  border-right: 1px dashed rgba(160, 140, 100, 0.3);
  pointer-events: none;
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
  color: #2c3a3f;
  margin-bottom: 8px;
}

.draft-line {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #475569;
  line-height: 1.7;
  margin-bottom: 4px;
}

.draft-line :deep(.ink-icon) {
  color: #a6b2c2;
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
  color: #2c3a3f;
  margin: 0;
}

.library-count {
  font-size: 12px;
  color: #94a3b8;
}

.status-select {
  appearance: none;
  padding: 7px 32px 7px 12px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 9px 5px 10px / 9px 5px 10px 4px;
  background: rgba(255, 253, 247, 0.82)
    url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='10' height='6'%3E%3Cpath d='M1 1l4 4 4-4' stroke='%23a58a5f' stroke-width='1.4' fill='none' stroke-linecap='round'/%3E%3C/svg%3E")
    no-repeat right 11px center;
  box-shadow: inset 0 2px 4px rgba(90, 70, 40, 0.08);
  font-family: var(--serif);
  font-size: 13.5px;
  color: var(--ink);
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
  border: 1px solid var(--paper-line);
  border-radius: 4px 12px 5px 11px / 11px 5px 12px 4px;
  padding: 16px;
  background: rgba(255, 253, 247, 0.72);
  box-shadow:
    0 2px 0 #e9dfc9,
    0 7px 12px -9px rgba(96, 78, 48, 0.24);
  transition: box-shadow 0.2s, transform 0.2s;
}

.topic-card:hover {
  transform: translateY(-2px);
  box-shadow:
    0 2px 0 #e9dfc9,
    0 10px 18px -10px rgba(96, 78, 48, 0.32);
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
  color: #2c3a3f;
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
  color: #356a72;
  cursor: pointer;
}
</style>