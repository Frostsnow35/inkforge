<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import { manuscriptApi, type VersionInfo } from '../api/modules/manuscript'
import { useManuscriptStore } from '../stores/manuscript'
import { memoryApi } from '../api/modules/ops'
import { agentApi, parseReport, type ReviewReport } from '../api/modules/agent'
import ReviewReportPanel from '../components/agent/ReviewReportPanel.vue'
import AssistantDrawer from '../components/agent/AssistantDrawer.vue'
import InkIcon from '../components/icons/InkIcon.vue'
import { useEventStore } from '../stores/event'
import { renderPreview } from '../utils/markdown'

const route = useRoute()
const router = useRouter()
const message = useMessage()
const store = useManuscriptStore()
const eventStore = useEventStore()

// ---------------- 编辑草稿与自动保存（A-3，防抖 2s） ----------------
const title = ref('')
const content = ref('')
const tags = ref<string[]>([])
const side = ref<'focus' | 'preview' | 'review'>('preview')
const reviewing = ref(false)
const report = ref<ReviewReport | null>(null)
const reviewed = ref('')
const snapshot = () => JSON.stringify([title.value, content.value, tags.value])
const dirty = ref(false)
const count = computed(() => Array.from(content.value.replace(/\s/g, '')).length)
const ready = ref(false)
const preference = ref('')
const savingPreference = ref(false)
const memoryOpen = ref(false)
async function rememberVoice() {
  if (!preference.value.trim() || savingPreference.value) return
  savingPreference.value = true
  try {
    await memoryApi.create({ category: 'PREFERENCE', content: preference.value.trim() })
    preference.value = ''
    memoryOpen.value = false
    message.success('已记住。下次可在写作笔法中指定这条偏好。')
  } finally { savingPreference.value = false }
}
const showAssistant = ref(false)

let debounceTimer: number | undefined
let suppressWatch = false


let saving: Promise<boolean> | null = null
async function flush(): Promise<boolean> {
  window.clearTimeout(debounceTimer)
  if (saving) return saving
  saving = (async () => {
    while (dirty.value) {
      const before = snapshot()
      try {
        await store.saveNow({ title: title.value, content: content.value, tags: [...tags.value] })
      } catch { return false }
      dirty.value = before !== snapshot()
    }
    return true
  })()
  try { return await saving } finally { saving = null }
}
watch([title, content, tags], () => {
  if (suppressWatch) return
  dirty.value = true
  window.clearTimeout(debounceTimer)
  debounceTimer = window.setTimeout(flush, 1800)
}, { deep: true, flush: 'sync' })
function protectDraft(event: BeforeUnloadEvent) {
  if (dirty.value) { event.preventDefault(); event.returnValue = '' }
}
onBeforeRouteLeave(async () => (await flush()) || window.confirm('保存失败，确定放弃本地修改并离开？'))
async function openAssistant() {
  if (await flush()) showAssistant.value = true
}
window.addEventListener('beforeunload', protectDraft)
onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', protectDraft)
  window.clearTimeout(debounceTimer)
})

async function loadManuscript() {
  await store.load(route.params.id as string)
  suppressWatch = true
  ready.value = true
  dirty.value = false
  store.lastSavedAt = ''
  const current = store.current!
  title.value = current.title
  content.value = current.content ?? ''
  tags.value = [...(current.tags ?? [])]
  suppressWatch = false
}

/** 冲突后点击刷新：放弃本地草稿，重拉服务端版本 */
async function reloadAfterConflict() {
  if (!window.confirm('加载服务器版本将放弃本地修改，继续吗？')) return
  window.clearTimeout(debounceTimer)
  await store.reloadCurrent()
  dirty.value = false
  suppressWatch = true
  title.value = store.current!.title
  content.value = store.current!.content ?? ''
  tags.value = [...(store.current!.tags ?? [])]
  suppressWatch = false
  store.saveFailed = false
  message.success('已加载服务端最新内容')
}

// ---------------- 版本（A-4/A-5） ----------------
const showVersions = ref(false)
const versions = ref<VersionInfo[]>([])
const versionLoading = ref(false)

async function openVersions() {
  showVersions.value = true
  versionLoading.value = true
  try {
    versions.value = await manuscriptApi.versions(route.params.id as string)
  } finally {
    versionLoading.value = false
  }
}

async function saveVersion() {
  if (!await flush()) return
  const version = await manuscriptApi.saveVersion(route.params.id as string)
  message.success(`已保存为版本 ${version.versionNo}`)
  await store.reloadCurrent()
  await openVersions()
}

async function rollback(v: VersionInfo) {
  if (!await flush()) return
  const rolled = await manuscriptApi.rollback(route.params.id as string, v.id)
  message.success(`已回滚：新增版本 ${rolled.versionNo}（${rolled.remark}）`)
  await loadManuscript()
  await openVersions()
}

// ---------------- 状态流转按钮（按状态显示，M1-5 事件同步） ----------------
const canSubmitReview = computed(
  () => ['DRAFT', 'TO_REVISE'].includes(store.current?.status ?? ''),
)
const canMarkRetro = computed(() => store.current?.status === 'PUBLISHED')

async function doSubmitReview() {
  if (reviewing.value || !await flush() || !store.current) return
  reviewing.value = true
  const baseline = snapshot()
  try {
    const response = await agentApi.submitReview(store.current.id)
    report.value = parseReport(response.content)
    reviewed.value = baseline
    side.value = 'review'
    await store.patchStatus()
  } finally { reviewing.value = false }
}

async function doMarkRetro() {
  await manuscriptApi.markRetro(route.params.id as string)
  await store.patchStatus()
  message.success('已标记复盘')
}

// 状态变更事件实时同步（M1-5 观察者闭环）
let unsubscribe: (() => void) | undefined
onMounted(async () => {
  await loadManuscript()
  unsubscribe = eventStore.subscribe('MANUSCRIPT_STATUS_CHANGED', (frame) => {
    if (!store.current) return
    if (frame.payload.manuscriptId !== store.current.id) return
    message.info(`稿件状态已更新：${frame.payload.from || '新建'} → ${frame.payload.to}`)
    store.patchStatus()
  })
})
onBeforeUnmount(() => unsubscribe?.())

const statusTagType: Record<string, 'default' | 'info' | 'warning' | 'success'> = {
  DRAFT: 'default',
  AI_REVIEWING: 'info',
  TO_REVISE: 'warning',
  FINAL_REVIEW: 'info',
  PUBLISHED: 'success',
  RETROED: 'success',
}
const statusLabel: Record<string, string> = {
  DRAFT: '草稿',
  AI_REVIEWING: 'AI 试读中',
  TO_REVISE: '可继续修改',
  FINAL_REVIEW: '作者确认',
  PUBLISHED: '已发布',
  RETROED: '已复盘',
}

const sourceLabel: Record<string, string> = {
  MANUAL: '手动',
  ROLLBACK: '回滚',
  AI_GENERATE: 'AI 生成',
  AGENT_REVISE: 'AI 改稿',
}
</script>

<template>
  <div v-if="ready && store.current" class="editor-page" @keydown.ctrl.s.prevent="flush" @keydown.meta.s.prevent="flush">
    <div class="ink-card editor-toolbar">
      <div class="toolbar-left">
        <n-button quaternary size="small" @click="router.push('/manuscripts')">← 返回列表</n-button>
        <n-tag :type="statusTagType[store.current.status] ?? 'default'" size="small" bordered>
          {{ statusLabel[store.current.status] ?? store.current.status }}
        </n-tag>
        <span class="save-state">
          {{ store.saving ? '保存中…' : store.saveFailed ? '保存失败' : dirty ? '有未保存修改' : store.lastSavedAt ? `已保存 ${store.lastSavedAt}` : '未修改' }}
        </span>
        <n-button
          v-if="store.saveFailed"
          size="tiny"
          type="warning"
          @click="reloadAfterConflict"
        >加载服务器版本</n-button>
      </div>
      <div class="toolbar-right">
        <n-button size="small" type="info" ghost @click="openAssistant">
          <InkIcon name="spark" :size="15" />
          <span class="tool-btn-text">请执笔帮忙</span>
        </n-button>
        <n-button size="small" @click="openVersions">版本历史</n-button>
        <n-button
          v-if="canSubmitReview"
          size="small"
          type="primary"
          :loading="reviewing" @click="doSubmitReview"
        >请青简试读</n-button>
        <n-button
          v-if="canMarkRetro"
          size="small"
          type="success"
          @click="doMarkRetro"
        >标记复盘</n-button>
      </div>
    </div>

    <div class="ink-card editor-title-card">
      <n-input
        v-model:value="title"
        class="title-input"
        placeholder="写下标题"
      />
      <n-dynamic-tags v-model:value="tags" />
    </div>

    <section class="ink-card editor-body-card">
      <div class="writing-tools">
        <strong>{{ count }} 字</strong>
        <button :aria-pressed="side === 'focus'" @click="side = 'focus'">专注</button>
        <button :aria-pressed="side === 'preview'" @click="side = 'preview'">笔记预览</button>
        <button v-if="report || store.current.status === 'FINAL_REVIEW'" :aria-pressed="side === 'review'" @click="side = 'review'">试读建议</button>
        <button :aria-expanded="memoryOpen" @click="memoryOpen = !memoryOpen">记下偏好</button>
        <button :disabled="!dirty || store.saving" @click="flush">保存</button>
      </div>
      <div v-if="memoryOpen" class="preference-note">
        <n-input v-model:value="preference" :disabled="savingPreference" placeholder="例如：保留口语停顿，结尾不催人点赞。" maxlength="400" />
        <n-button :loading="savingPreference" :disabled="!preference.trim()" @click="rememberVoice">写入记忆</n-button>
      </div>
      <div class="writing-pages" :class="{ focus: side === 'focus' }">
        <textarea v-model="content" aria-label="稿件正文" placeholder="从最想说的那句话写起…" />
        <aside v-if="side === 'preview'" class="preview-area">
          <h2>{{ title || '未命名笔记' }}</h2>
          <div v-html="renderPreview(content)" />
          <p class="tags">{{ tags.map(t => t.startsWith('#') ? t : `#${t}`).join('  ') }}</p>
        </aside>
        <aside v-if="side === 'review'" class="preview-area">
          <p v-if="report && reviewed !== snapshot()">稿件已改动，以下为上次批注。</p>
          <ReviewReportPanel :items="report?.items ?? []" :id="store.current.id" :draft="{ title, content, tags }"
            @apply="draft => { title = draft.title; content = draft.content; tags = draft.tags }" />
        </aside>
      </div>
    </section>

    <n-drawer v-model:show="showVersions" :width="'min(420px,100vw)'" placement="right">
      <n-drawer-content title="版本历史（仅插入，永不覆盖）">
        <n-space style="margin-bottom: 12px;">
          <n-button size="small" type="primary" :loading="versionLoading" @click="saveVersion">
            保存当前内容为新版本
          </n-button>
        </n-space>
        <n-list v-if="versions.length" hoverable clickable>
          <n-list-item v-for="v in versions" :key="v.id">
            <n-space justify="space-between" align="center">
              <n-space vertical :size="2">
                <n-space align="center" :size="8">
                  <strong>版本 {{ v.versionNo }}</strong>
                  <n-tag size="tiny" :bordered="false">{{ sourceLabel[v.source] ?? v.source }}</n-tag>
                  <span v-if="v.remark" style="font-size: 12px; color: #8a9aa5;">{{ v.remark }}</span>
                </n-space>
                <span style="font-size: 12px; color: #8a9aa5;">
                  {{ new Date(v.createdAt).toLocaleString('zh-CN', { hour12: false }) }}
                </span>
              </n-space>
              <n-popconfirm @positive-click="rollback(v)">
                <template #trigger>
                  <n-button size="tiny">回滚到此版本</n-button>
                </template>
                回滚会以「新版本」方式追加，不覆盖历史，确认？
              </n-popconfirm>
            </n-space>
          </n-list-item>
        </n-list>
        <n-empty v-else description="暂无版本" />
      </n-drawer-content>
    </n-drawer>

    <AssistantDrawer
      v-model:show="showAssistant"
      :manuscript-id="store.current?.id ?? 0"
      :source-text="[title, content, tags.join(' ')].filter(Boolean).join('\n')"
      @applied="loadManuscript"
    />
  </div>
</template>

<style scoped>
.editor-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.editor-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  flex-wrap: wrap;
}

.toolbar-left,
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.save-state {
  font-size: 15px;
  color: #57695e;
}

.tool-btn-text {
  margin-left: 4px;
}

.editor-title-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px 18px;
}

.title-input :deep(.n-input__input-el) {
  font-size: 18px;
  font-weight: 600;
  height: 42px;
}

.editor-toolbar::before,
.editor-title-card::before {
  display: none;
}

.editor-body-card {
  padding: 8px 18px 18px;
}

.editor-toolbar :deep(.n-button){font-size:15px;min-height:36px}
.editor-page .ink-card{box-shadow:none;background:transparent;border:0}
.editor-page .ink-card::before,.editor-page .ink-card::after{display:none}
.editor-page .editor-toolbar{border-bottom:1px solid #cbb590;border-radius:0}
.editor-page .editor-title-card{padding-bottom:0}
.editor-page .title-input :deep(.n-input__input-el){font: bold 24px var(--serif)}
.writing-tools{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin:8px 0 16px}
.writing-tools strong{margin-right:auto}
.writing-tools button{cursor:pointer;border:0;background:none;font-size:16px;color:#425753;padding:8px}
.writing-tools button[aria-pressed=true]{color:#963729;box-shadow:inset 0 -2px #963729}
.writing-tools button:disabled{opacity:.5;cursor:default}
.preference-note{display:flex;gap:10px;margin-bottom:18px}
.writing-pages{display:grid;grid-template-columns:minmax(0,1fr) minmax(290px,38%);gap:24px}
.writing-pages.focus{grid-template-columns:minmax(0,780px);justify-content:center}
.writing-pages textarea{resize:vertical;border:0;background:repeating-linear-gradient(transparent 0 35px,#daceb7 35px 36px) local;font-family:inherit;font-size:18px;line-height:36px;min-height:54vh;color:#263a34;padding:0 6px}
.preview-area{max-height:60vh;overflow:auto;overflow-wrap:anywhere;background:#e9dec8;border:1px solid #eadfc8;border-radius:18px;padding:8px 20px;font-size:16px;line-height:1.85}
.preview-area h2{font-size:21px;line-height:1.5}.tags{color:#33647a}
@media(max-width:860px){.writing-pages{grid-template-columns:minmax(0,1fr)}.writing-pages textarea{min-height:38vh}.writing-tools{gap:2px}.editor-body-card{padding:10px}}
</style>
