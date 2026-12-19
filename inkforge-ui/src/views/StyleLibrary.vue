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
    <!-- 上传 -->
    <section class="card">
      <div class="upload-row">
        <input ref="fileInput" type="file" accept=".md,.txt" class="file-input" @change="onFileChange" />
        <select v-model="uploadDocType" class="select" :disabled="!selectedFile">
          <option value="REPRESENTATIVE">代表作</option>
          <option value="NOTE">学习笔记</option>
          <option value="DEVLOG">开发日志</option>
        </select>
        <button class="btn primary" :disabled="!selectedFile || uploading" @click="upload">
          {{ uploading ? '上传中' : '上传入库' }}
        </button>
      </div>
    </section>

    <!-- 索引指纹 -->
    <section v-if="indexMeta && indexMeta.dim" class="card meta-card">
      <span class="meta-item">向量索引</span>
      <span class="meta-item">{{ indexMeta.provider }} · {{ indexMeta.model }} · {{ indexMeta.dim }} 维</span>
      <span class="spacer" />
      <button class="btn ghost tiny" @click="rebuildAll">全部重建</button>
    </section>

    <!-- 检索测试 -->
    <section class="card">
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
    <section class="card">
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

      <div v-if="!docs.length" class="empty">上传你的笔记，让写手学会你的文风</div>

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
  background: #fff;
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.06);
}

.upload-row,
.search-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.file-input {
  flex: 1;
  font-size: 12px;
}

.select {
  padding: 8px 12px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 13px;
  outline: none;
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

.kw-input.grow {
  flex: 1;
}

.btn {
  border: none;
  border-radius: 8px;
  padding: 8px 18px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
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

.btn.tiny.warning {
  color: #f59e0b;
}

.btn.tiny.danger {
  color: #ef4444;
}

.btn.tiny.danger:hover {
  background: #fef2f2;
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
  background: #f8fafc;
}

.hit-score {
  font-size: 12px;
  font-weight: 600;
  color: #3370ff;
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
  color: #1f2d3d;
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
  border: 1px solid #e9edf2;
  border-radius: 12px;
}

.status-badge {
  font-size: 11px;
  padding: 3px 10px;
  border-radius: 999px;
  white-space: nowrap;
}

.status-badge.processing {
  background: #eff6ff;
  color: #3370ff;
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
  color: #1f2d3d;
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
  background: #f8fafc;
  margin-bottom: 8px;
}

.chunk-seq {
  font-size: 12px;
  font-weight: 600;
  color: #3370ff;
  white-space: nowrap;
}

.chunk-content {
  font-size: 12px;
  color: #334155;
  line-height: 1.7;
}
</style>