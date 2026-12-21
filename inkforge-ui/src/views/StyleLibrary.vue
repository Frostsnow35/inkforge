<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useMessage } from 'naive-ui'
import {
  styleApi,
  type StyleDoc,
  type StyleChunk,
  type SearchResult,
  type IndexMeta,
} from '../api/modules/style'
import InkIcon from '../components/icons/InkIcon.vue'
import EmptyState from '../components/common/EmptyState.vue'

const message = useMessage()

// ---------------- 上传（C-1） ----------------
const fileInput = ref<HTMLInputElement | null>(null)
const selectedFile = ref<File | null>(null)
const uploadDocType = ref('NOTE')
const uploading = ref(false)

const docTypeOptions = [
  { label: '代表作', value: 'REPRESENTATIVE' },
  { label: '学习笔记', value: 'NOTE' },
  { label: '开发日志', value: 'DEVLOG' },
]

function onFileChange(event: Event) {
  const files = (event.target as HTMLInputElement).files
  selectedFile.value = files && files.length ? files[0] : null
}

async function upload() {
  if (!selectedFile.value) {
    message.warning('先选择文件')
    return
  }
  uploading.value = true
  try {
    await styleApi.upload(selectedFile.value, uploadDocType.value)
    message.success('已上传，处理中')
    selectedFile.value = null
    if (fileInput.value) fileInput.value.value = ''
    await loadList()
    startPolling()
  } finally {
    uploading.value = false
  }
}

// ---------------- 列表（C-6） ----------------
const listLoading = ref(false)
const filterType = ref<string | null>(null)
const filterKeyword = ref('')
const docs = ref<StyleDoc[]>([])

const docTypeLabels: Record<string, string> = {
  REPRESENTATIVE: '代表作',
  NOTE: '学习笔记',
  DEVLOG: '开发日志',
}

async function loadList() {
  listLoading.value = true
  try {
    const result = await styleApi.list({
      docType: filterType.value || undefined,
      keyword: filterKeyword.value || undefined,
      page: 0,
      size: 50,
    })
    docs.value = result.content
  } finally {
    listLoading.value = false
  }
}

const processingCount = computed(() =>
  docs.value.filter(d => d.status === 'PROCESSING').length,
)

// PROCESSING 文档轮询刷新（兜底，正常走 SSE）
let pollTimer: number | undefined

function startPolling() {
  stopPolling()
  pollTimer = window.setInterval(async () => {
    if (processingCount.value === 0) {
      stopPolling()
      return
    }
    for (const doc of docs.value.filter(d => d.status === 'PROCESSING')) {
      const latest = await styleApi.status(doc.id)
      const idx = docs.value.findIndex(d => d.id === doc.id)
      if (idx >= 0) {
        docs.value[idx] = latest
      }
    }
  }, 3000)
}

function stopPolling() {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = undefined
  }
}

async function reprocess(doc: StyleDoc) {
  await styleApi.reprocess(doc.id)
  message.success('已重新处理')
  await loadList()
  startPolling()
}

async function remove(doc: StyleDoc) {
  await styleApi.remove(doc.id)
  message.success('已删除（向量数据级联清理）')
  await loadList()
}

// ---------------- 分块预览（C-2） ----------------
const showChunks = ref(false)
const chunks = ref<StyleChunk[]>([])
const chunkDocName = ref('')

async function openChunks(doc: StyleDoc) {
  chunkDocName.value = doc.name
  chunks.value = await styleApi.chunks(doc.id)
  showChunks.value = true
}

// ---------------- 检索测试（11.4 调试入口） ----------------
const searchText = ref('')
const searchTesting = ref(false)
const searchResult = ref<SearchResult | null>(null)

async function runSearchTest() {
  if (!searchText.value.trim()) return
  searchTesting.value = true
  try {
    searchResult.value = await styleApi.searchTest(searchText.value)
  } finally {
    searchTesting.value = false
  }
}

async function rebuildAll() {
  await styleApi.rebuildAll()
  message.success('已触发全部文档重建')
  await loadList()
  startPolling()
}

// ---------------- 索引指纹（11.4） ----------------
const indexMeta = ref<IndexMeta | null>(null)

async function loadIndexMeta() {
  const result = await styleApi.searchTest('指纹探测')
  indexMeta.value = result.indexMeta
}

onMounted(async () => {
  await loadList()
  await loadIndexMeta()
  startPolling()
})

onUnmounted(stopPolling)
</script>

<template>
  <div class="page">
    <div class="ink-page-head">
      <span class="ink-page-icon"><InkIcon name="style" :size="24" /></span>
      <div class="ink-page-text">
        <span class="ink-page-title">风格库</span>

      </div>
    </div>

    <!-- 上传 -->
    <section class="ink-card card">
      <div class="upload-row">
        <input ref="fileInput" type="file" accept=".md,.txt" class="file-input" @change="onFileChange" />
        <select v-model="uploadDocType" class="select" :disabled="!selectedFile">
          <option value="REPRESENTATIVE">代表作</option>
          <option value="NOTE">学习笔记</option>
          <option value="DEVLOG">开发日志</option>
        </select>
        <button class="btn primary" :disabled="!selectedFile || uploading" @click="upload">
          <InkIcon name="plus" :size="15" />
          {{ uploading ? '上传中' : '上传入库' }}
        </button>
      </div>
    </section>

    <!-- 索引指纹 -->
    <section v-if="indexMeta && indexMeta.dim" class="ink-card card meta-card">
      <span class="meta-item">向量索引</span>
      <span class="meta-item">{{ indexMeta.provider }} · {{ indexMeta.model }} · {{ indexMeta.dim }} 维</span>
      <span class="spacer" />
      <button class="btn ghost tiny" @click="rebuildAll">全部重建</button>
    </section>

    <!-- 检索测试 -->
    <section class="ink-card card">
      <div class="search-row">
        <input
          v-model="searchText"
          class="kw-input grow"
          placeholder="检索测试：输入一段文本，查看命中的风格片段与相似度"
          @keyup.enter="runSearchTest"
        />
        <button class="btn primary" :disabled="searchTesting || !searchText.trim()" @click="runSearchTest">
          {{ searchTesting ? '检索中' : '检索' }}
        </button>
      </div>
      <div v-if="searchResult?.error" class="search-error">{{ searchResult.error }}</div>
      <div v-if="searchResult?.hits?.length" class="hit-list">
        <div v-for="hit in searchResult.hits" :key="hit.chunkId" class="hit-item">
          <span class="hit-score">{{ (hit.score * 100).toFixed(1) }}%</span>
          <span class="hit-content">{{ hit.content }}</span>
        </div>
      </div>
    </section>

    <!-- 文档列表 -->
    <section class="ink-card card">
      <div class="list-toolbar">
        <h2 class="section-title">风格文档</h2>
        <span class="spacer" />
        <input
          v-model="filterKeyword"
          class="kw-input small"
          placeholder="关键词"
          @keyup.enter="loadList"
        />
        <select v-model="filterType" class="select" @change="loadList">
          <option value="">全部类型</option>
          <option v-for="o in docTypeOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
        </select>
      </div>

      <EmptyState
        v-if="!docs.length"
        title="还没有风格文档"

      />

      <div class="doc-list">
        <div v-for="doc in docs" :key="doc.id" class="doc-row">
          <span
            class="status-badge"
            :class="doc.status.toLowerCase()"
          >{{ doc.status === 'PROCESSING' ? '处理中' : doc.status === 'DONE' ? '已入库' : '失败' }}</span>
          <div class="doc-info">
            <div class="doc-name">{{ doc.name }}</div>
            <div class="doc-meta">
              {{ docTypeLabels[doc.docType] ?? doc.docType }} · {{ doc.chunkCount ?? '—' }} 块 ·
              {{ doc.charCount }} 字 · {{ new Date(doc.createdAt).toLocaleString('zh-CN', { hour12: false }) }}
              <span v-if="doc.failReason" class="fail-reason">（{{ doc.failReason }}）</span>
            </div>
          </div>
          <div class="doc-actions">
            <button v-if="doc.status === 'DONE'" class="btn tiny" @click="openChunks(doc)">分块</button>
            <button v-if="doc.status === 'FAILED'" class="btn tiny warning" @click="reprocess(doc)">重试</button>
            <button class="btn tiny danger" @click="remove(doc)">删除</button>
          </div>
        </div>
      </div>
    </section>

    <!-- 分块抽屉 -->
    <n-drawer v-model:show="showChunks" :width="440" placement="right">
      <n-drawer-content :title="`分块预览 · ${chunkDocName}`" :bordered="false">
        <n-empty v-if="!chunks.length" description="暂无分块" />
        <div v-for="chunk in chunks" :key="chunk.id" class="chunk-item">
          <span class="chunk-seq">#{{ chunk.seqNo }}</span>
          <span class="chunk-content">{{ chunk.content }}</span>
        </div>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<script lang="ts">
import { NDrawer, NDrawerContent, NEmpty } from 'naive-ui'
export default { components: { NDrawer, NDrawerContent, NEmpty } }
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card {
  padding: 20px;
}

.upload-row,
.search-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.file-input {
  flex: 1;
  font-size: 13.5px;
  color: #5c6b6f;
}

.file-input::file-selector-button {
  margin-right: 12px;
  padding: 7px 16px;
  border: 1px solid #7f2e25;
  border-radius: 4px;
  background: linear-gradient(180deg, #c96652, #ab4638);
  color: #fff6e9;
  font-family: var(--serif);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 0 #7f2e25;
}

.select {
  appearance: none;
  padding: 8px 34px 8px 12px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 9px 5px 10px / 9px 5px 10px 4px;
  background: rgba(255, 253, 247, 0.82)
    url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='10' height='6'%3E%3Cpath d='M1 1l4 4 4-4' stroke='%23a58a5f' stroke-width='1.4' fill='none' stroke-linecap='round'/%3E%3C/svg%3E")
    no-repeat right 12px center;
  box-shadow: inset 0 2px 4px rgba(90, 70, 40, 0.08);
  font-family: var(--serif);
  font-size: 13.5px;
  color: var(--ink);
  outline: none;
}

.select:focus {
  border-color: #b07a2e;
}

.kw-input {
  padding: 10px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 9px 5px 10px / 9px 5px 10px 4px;
  background: rgba(255, 253, 247, 0.82);
  box-shadow: inset 0 2px 4px rgba(90, 70, 40, 0.08);
  font-family: var(--serif);
  font-size: 14px;
  color: var(--ink);
  outline: none;
}

.kw-input:focus {
  border-color: #356a72;
}

.kw-input.small {
  padding: 6px 10px;
  width: 180px;
  font-size: 12px;
}

.kw-input.grow {
  flex: 1;
}

.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 18px;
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
  white-space: nowrap;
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

.btn.tiny.warning {
  color: #b97f2a;
}

.btn.tiny.danger {
  color: #b84a3f;
}

.btn.tiny.danger:hover {
  background: rgba(184, 74, 63, 0.08);
}

.meta-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 20px;
}

.meta-item {
  font-size: 12px;
  color: #64748b;
}

.search-error {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12px;
}

.hit-list {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.hit-item {
  display: flex;
  gap: 12px;
  align-items: baseline;
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(247, 242, 231, 0.7);
}

.hit-score {
  font-size: 12px;
  font-weight: 600;
  color: #356a72;
  white-space: nowrap;
}

.hit-content {
  font-size: 12px;
  color: #334155;
  line-height: 1.6;
}

.list-toolbar {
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

.empty {
  padding: 40px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}

.doc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.doc-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 11px 5px 10px / 10px 5px 11px 4px;
  background: rgba(255, 253, 247, 0.72);
  box-shadow:
    0 2px 0 #e9dfc9,
    0 7px 12px -9px rgba(96, 78, 48, 0.26);
}

.status-badge {
  font-size: 11px;
  padding: 3px 10px;
  border-radius: 999px;
  white-space: nowrap;
}

.status-badge.processing {
  background: #eff6ff;
  color: #356a72;
}

.status-badge.done {
  background: #ecfdf5;
  color: #10b981;
}

.status-badge.failed {
  background: #fef2f2;
  color: #ef4444;
}

.doc-info {
  flex: 1;
  min-width: 0;
}

.doc-name {
  font-size: 13px;
  font-weight: 600;
  color: #2c3a3f;
  margin-bottom: 2px;
}

.doc-meta {
  font-size: 11px;
  color: #94a3b8;
}

.fail-reason {
  color: #ef4444;
}

.doc-actions {
  display: flex;
  gap: 6px;
}

.chunk-item {
  display: flex;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: rgba(247, 242, 231, 0.7);
  margin-bottom: 8px;
}

.chunk-seq {
  font-size: 12px;
  font-weight: 600;
  color: #356a72;
  white-space: nowrap;
}

.chunk-content {
  font-size: 12px;
  color: #334155;
  line-height: 1.7;
}
</style>