<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import { manuscriptApi, type VersionInfo } from '../api/modules/manuscript'
import { useManuscriptStore } from '../stores/manuscript'
import AssistantDrawer from '../components/agent/AssistantDrawer.vue'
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
const activeTab = ref<'edit' | 'preview'>('edit')
const showAssistant = ref(false)

let debounceTimer: number | undefined
let suppressWatch = false


function scheduleAutosave() {
  if (suppressWatch) return
  window.clearTimeout(debounceTimer)
  debounceTimer = window.setTimeout(() => {
    store.saveNow({ title: title.value, content: content.value, tags: [...tags.value] })
      .catch(() => {
        // 冲突（409）等失败：拦截器已弹消息；标记显示刷新按钮
      })
  }, 2000)
}

watch([title, content, tags], scheduleAutosave, { deep: true })

onBeforeUnmount(() => {
  window.clearTimeout(debounceTimer)
})

async function loadManuscript() {
  suppressWatch = true
  await store.load(route.params.id as string)
  const current = store.current!
  title.value = current.title
  content.value = current.content ?? ''
  tags.value = [...(current.tags ?? [])]
  suppressWatch = false
}

/** 冲突后点击刷新：放弃本地草稿，重拉服务端版本 */
async function reloadAfterConflict() {
  await store.reloadCurrent()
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
  const version = await manuscriptApi.saveVersion(route.params.id as string)
  message.success(`已保存为版本 ${version.versionNo}`)
  await store.reloadCurrent()
  await openVersions()
}

async function rollback(v: VersionInfo) {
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
  await manuscriptApi.submitReview(route.params.id as string)
  await store.patchStatus()
  message.success('已提交 AI 审稿')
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
  AI_REVIEWING: 'AI 审稿中',
  TO_REVISE: '待修改',
  FINAL_REVIEW: '人工终审',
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
  <div v-if="store.current">
    <n-space justify="space-between" align="center" style="margin-bottom: 12px;">
      <n-space align="center">
        <n-button quaternary size="small" @click="router.push('/')">← 返回列表</n-button>
        <n-tag :type="statusTagType[store.current.status] ?? 'default'" size="small" bordered>
          {{ statusLabel[store.current.status] ?? store.current.status }}
        </n-tag>
        <span style="font-size: 12px; color: #8a9aa5;">
          {{ store.saving ? '保存中…' : store.lastSavedAt ? `已保存 ${store.lastSavedAt}` : '未修改' }}
        </span>
        <n-button
          v-if="store.saveFailed"
          size="tiny"
          type="warning"
          @click="reloadAfterConflict"
        >内容有冲突，点击加载最新</n-button>
      </n-space>
      <n-space>
        <n-button size="small" type="info" ghost @click="showAssistant = true">AI 助手</n-button>
        <n-button size="small" @click="openVersions">版本历史</n-button>
        <n-button
          v-if="canSubmitReview"
          size="small"
          type="primary"
          @click="doSubmitReview"
        >提交 AI 审稿</n-button>
        <n-button
          v-if="canMarkRetro"
          size="small"
          type="success"
          @click="doMarkRetro"
        >标记复盘</n-button>
      </n-space>
    </n-space>

    <n-input
      v-model:value="title"
      placeholder="标题（20 字内效果最佳）"
      style="margin-bottom: 12px; font-size: 18px; font-weight: 600;"
    />

    <n-dynamic-tags v-model:value="tags" style="margin-bottom: 12px;" />

    <n-tabs v-model:value="activeTab" type="line" size="small">
      <n-tab name="edit" tab="编辑">
        <n-input
          v-model:value="content"
          type="textarea"
          :autosize="{ minRows: 18, maxRows: 40 }"
          placeholder="正文（Markdown；空行分段）"
        />
      </n-tab>
      <n-tab name="preview" tab="预览">
        <div class="preview-area" v-html="renderPreview(content)" />
      </n-tab>
    </n-tabs>

    <n-drawer v-model:show="showVersions" :width="420" placement="right">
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
        <n-empty v-else description="还没有版本，点击上方按钮保存第一个版本" />
      </n-drawer-content>
    </n-drawer>

    <AssistantDrawer
      v-model:show="showAssistant"
      :manuscript-id="store.current?.id ?? 0"
      @applied="loadManuscript"
    />
  </div>
</template>

<style scoped>
.preview-area {
  min-height: 360px;
  padding: 16px 20px;
  background: #fff;
  border-radius: 12px;
  line-height: 1.8;
}
.preview-para {
  margin-bottom: 14px;
}
.preview-empty {
  color: #8a9aa5;
  padding: 40px;
  text-align: center;
}
</style>