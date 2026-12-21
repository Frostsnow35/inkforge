<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useMessage } from 'naive-ui'
import {
  NButton, NForm, NFormItem, NInput, NInputNumber, NModal, NPopconfirm,
  NSelect, NSwitch, NTabPane, NTabs, NSpace,
} from 'naive-ui'
import EmptyState from '../components/common/EmptyState.vue'
import InkIcon from '../components/icons/InkIcon.vue'
import { apiPost } from '../api/http'
import {
  providerApi, usageApi, settingsApi,
  type ProviderItem, type ProviderUpsertRequest,
  type UsageSummary, type SettingsView,
} from '../api/modules/settings'

const message = useMessage()

// ---------------- Provider 管理（F-1/F-2/F-3） ----------------
const providers = ref<ProviderItem[]>([])
const showProviderModal = ref(false)
const editingProviderId = ref<number | null>(null)
const providerForm = reactive<ProviderUpsertRequest>({
  name: '', providerType: '', baseUrl: '',
  apiKey: '', models: [], backup: false,
})
const providerTypeOptions = [
  { label: '智谱 GLM', value: 'ZHIPU' },
  { label: 'DeepSeek', value: 'DEEPSEEK' },
  { label: '通义 DashScope', value: 'DASHSCOPE' },
]
const selectedModel = ref<string | null>(null)
const savingProvider = ref(false)
const discovering = ref(false)
const discoveredModels = ref<string[]>([])
const discoveryMessage = ref('')
const modelChoices = computed(() => [...new Set([...providerForm.models, ...discoveredModels.value])].map(id => ({ label: id, value: id })))
let discoveryRevision = 0
watch([() => providerForm.baseUrl, () => providerForm.apiKey, () => providerForm.providerType, () => showProviderModal.value], () => {
  discoveryRevision++
  discoveredModels.value = []
  discoveryMessage.value = ''
  discovering.value = false
}, { flush: 'sync' })
async function discoverModels() {
  const ticket = ++discoveryRevision
  discovering.value = true
  discoveryMessage.value = ''
  try {
    const result = await providerApi.discoverModels({
      providerId: editingProviderId.value ?? undefined,
      providerType: providerForm.providerType,
      baseUrl: providerForm.baseUrl.trim(),
      apiKey: providerForm.apiKey?.trim() || undefined,
    })
    if (ticket !== discoveryRevision) return
    discoveredModels.value = result.models
    discoveryMessage.value = result.message || '已获取 ' + result.models.length + ' 个模型'
  } finally { if (ticket === discoveryRevision) discovering.value = false }
}
const testingId = ref<number | null>(null)
/** 编辑时的只读快照：接入地址、Key 尾号、模型清单等细节收进弹窗 */
const editingSnapshot = ref<ProviderItem | null>(null)

function statusClass(p: ProviderItem) {
  if (p.lastTestOk === null) return 'idle'
  return p.lastTestOk ? 'ok' : 'err'
}

function statusText(p: ProviderItem) {
  if (p.lastTestOk === null) return '尚未测试'
  return p.lastTestOk ? '连通正常' : '连通失败'
}

async function loadProviders() {
  providers.value = await providerApi.list()
}

function openCreate() {
  selectedModel.value = null
  editingProviderId.value = null
  editingSnapshot.value = null
  Object.assign(providerForm, {
    name: '', providerType: '', baseUrl: '',
    apiKey: '', models: [], backup: false,
  })
  showProviderModal.value = true
}

function openEdit(p: ProviderItem) {
  selectedModel.value = p.models[0] ?? null
  editingProviderId.value = p.id
  editingSnapshot.value = p
  Object.assign(providerForm, {
    name: p.name, providerType: p.providerType, baseUrl: p.baseUrl,
    apiKey: '', models: [...p.models], backup: p.backup,
  })
  showProviderModal.value = true
}

async function saveProvider() {
  if (!selectedModel.value?.trim() || savingProvider.value) return
  savingProvider.value = true
  try {
    const provider = { ...providerForm, models: [selectedModel.value.trim()] }
    if (!provider.apiKey) delete provider.apiKey
    await providerApi.saveGlobal({ providerId: editingProviderId.value ?? undefined, provider, modelName: selectedModel.value.trim() })
    message.success('已应用到全局')
    showProviderModal.value = false
    await loadProviders()
  } finally { savingProvider.value = false }
}

async function testProvider(p: ProviderItem) {
  testingId.value = p.id
  try {
    const result = await providerApi.test(p.id)
    result.success
      ? message.success(`连通成功（${result.message}）`)
      : message.error(`连通失败（${result.errorKind}）：${result.message}`)
    await loadProviders()
  } finally {
    testingId.value = null
  }
}

async function activate(p: ProviderItem) {
  await providerApi.setActive(p.id)
  message.success(`已切换当前 Provider：${p.name}`)
  await loadProviders()
}

async function removeProvider(p: ProviderItem) {
  await providerApi.remove(p.id)
  message.success('已删除')
  await loadProviders()
}

// ---------------- 用量（H-2 雏形） ----------------
const usage = ref<UsageSummary | null>(null)

async function loadUsage() {
  usage.value = await usageApi.summary()
}

// ---------------- 运行时配置 ----------------
const settings = ref<SettingsView | null>(null)
const budgetForm = reactive({ monthlyLimitYuan: 50, warnPercent1: 80, warnPercent2: 100 })
const autoSaveMs = ref(2000)

async function loadSettings() {
  settings.value = await settingsApi.get()
  budgetForm.monthlyLimitYuan = settings.value.budget.monthlyLimitYuan
  budgetForm.warnPercent1 = settings.value.budget.warnPercent1
  budgetForm.warnPercent2 = settings.value.budget.warnPercent2
  autoSaveMs.value = settings.value.autoSaveIntervalMs
}

async function saveSettings() {
  await settingsApi.update({
    budget: { ...budgetForm },
    autoSaveIntervalMs: autoSaveMs.value,
  })
  message.success('已保存（即时生效）')
  await loadSettings()
}

async function resetDemo() {
  if (
    !window.confirm(
      '会清空稿件、选题、风格库、记忆、流水线与用量记录，保留 Provider 与设置。确认？',
    )
  ) {
    return
  }
  await apiPost<void>('/api/admin/reset-demo')
  message.success('已清空，可以重新开始')
}

const loadingConfig = ref(true)
const unavailable = ref(false)
async function loadConfig() {
  loadingConfig.value = true
  const results = await Promise.allSettled([loadProviders(), loadUsage(), loadSettings()])
  unavailable.value = results.some(r => r.status === 'rejected')
  loadingConfig.value = false
}
onMounted(loadConfig)

const taskTypeLabels: Record<string, string> = { WRITER: '写作', EDITOR: '审稿', PLANNER: '选题策划', RETRO: '复盘', REVISE: '改稿', EMBEDDING: '向量化' }
const providerTypeLabels: Record<string, string> = {
  ZHIPU: '智谱 GLM', DEEPSEEK: 'DeepSeek', DASHSCOPE: '通义 DashScope',
}
</script>

<template>
  <div class="ink-page-head">
    <span class="ink-page-icon"><InkIcon name="settings" :size="22" /></span>
    <span class="ink-page-title">设置</span>
  </div>

  <p v-if="loadingConfig" role="status">正在读取设置…</p>
  <div v-else-if="unavailable" role="alert">设置未完整加载，原配置未更改。 <n-button @click="loadConfig">重新连接</n-button></div>
  <n-tabs v-else type="line" animated>
    <!-- ============ Provider ============ -->
    <n-tab-pane name="providers" tab="Provider">
      <div class="provider-toolbar">
        <n-button type="primary" @click="openCreate">新增 Provider</n-button>
      </div>

      <EmptyState v-if="!providers.length" title="还没有配置 Provider" />

      <div v-else class="provider-list">
        <div
          v-for="p in providers"
          :key="p.id"
          class="provider-card"
          :class="{ active: p.active }"
        >
          <span class="provider-dot" :class="statusClass(p)" :title="statusText(p)" />
          <div class="provider-main">
            <div class="provider-name-row">
              <span class="provider-name">{{ p.name }}</span>
              <span v-if="p.active" class="provider-current">全局使用</span>
            </div>
            <span class="provider-type">{{ p.models[0] || providerTypeLabels[p.providerType] || p.providerType }}</span>
          </div>
          <div class="provider-actions">
            <button class="pact" :disabled="testingId === p.id" @click="testProvider(p)">
              {{ testingId === p.id ? '测试中' : '测试' }}
            </button>
            <button v-if="!p.active" class="pact pact-primary" @click="activate(p)">设为当前</button>
            <button class="pact" @click="openEdit(p)">编辑</button>
            <n-popconfirm @positive-click="removeProvider(p)">
              <template #trigger>
                <button class="pact pact-danger">删除</button>
              </template>
              删除后不可恢复（被模型分级引用时会被拒绝），确认？
            </n-popconfirm>
          </div>
        </div>
      </div>

      <n-modal
        v-model:show="showProviderModal" preset="card" style="width: 560px;"
        :title="editingProviderId === null ? '新增 Provider' : '编辑 Provider'"
      >
        <div v-if="editingSnapshot" class="provider-detail">
          <div class="detail-row">
            <span class="detail-key">接入地址</span>
            <code class="detail-val">{{ editingSnapshot.baseUrl }}</code>
          </div>
          <div class="detail-row">
            <span class="detail-key">Key 尾号</span>
            <code class="detail-val">****{{ editingSnapshot.apiKeyTail }}</code>
          </div>
          <div class="detail-row">
            <span class="detail-key">模型</span>
            <code class="detail-val">{{ editingSnapshot.models[0] || '未配置' }}</code>
          </div>
          <div class="detail-row">
            <span class="detail-key">角色</span>
            <code class="detail-val">{{ editingSnapshot.backup ? '备用' : '主力' }}</code>
          </div>
        </div>
        <n-form label-placement="left" label-width="90">
          <n-form-item label="名称">
            <n-input v-model:value="providerForm.name" placeholder="名称" />
          </n-form-item>
          <n-form-item label="类型">
            <n-select v-model:value="providerForm.providerType" :options="providerTypeOptions" placeholder="选择类型" />
          </n-form-item>
          <n-form-item label="Base URL">
            <n-input v-model:value="providerForm.baseUrl" />
          </n-form-item>
          <n-form-item label="API Key">
            <n-input
              v-model:value="providerForm.apiKey" type="password" show-password-on="click"
              :placeholder="editingProviderId === null ? '粘贴 API Key（加密入库，不回显）' : '留空 = 不变更 Key'"
            />
          </n-form-item>
          <n-form-item label="在线模型">
            <div>
              <n-button :loading="discovering" :disabled="!providerForm.providerType || !providerForm.baseUrl.trim() || (!editingProviderId && !providerForm.apiKey?.trim())" @click="discoverModels">获取模型</n-button>
              <span v-if="discoveryMessage" role="status" style="display:block;margin-top:8px">{{ discoveryMessage }}</span>
            </div>
          </n-form-item>
          <n-form-item label="模型">
            <n-select
              v-model:value="selectedModel" tag filterable
              :options="modelChoices" placeholder="选择或输入一个模型"
            />
          </n-form-item>
          <n-form-item label="备用">
            <n-switch v-model:value="providerForm.backup" />
          </n-form-item>
        </n-form>
        <n-space justify="end">
          <n-button @click="showProviderModal = false">取消</n-button>
          <n-button type="primary" :loading="savingProvider" :disabled="!selectedModel?.trim() || !providerForm.name.trim() || !providerForm.providerType || !providerForm.baseUrl.trim() || (editingProviderId === null && !providerForm.apiKey?.trim())" @click="saveProvider">保存并应用</n-button>
        </n-space>
      </n-modal>
    </n-tab-pane>

  </n-tabs>

  <!-- ============ 高级设置（默认折叠） ============ -->
  <details class="ink-card ink-advanced">
    <summary>高级设置</summary>
    <div class="advanced-body">
      <section v-if="usage" class="adv-section">
        <h3 class="ink-section-title">用量</h3>
        <div class="stat-grid">
          <div class="stat-card">
            <span class="stat-label">总调用</span>
            <span class="stat-value">{{ usage.totalCalls }}</span>
            <span class="stat-sub">失败 {{ usage.failedCalls }} 次</span>
          </div>
          <div class="stat-card">
            <span class="stat-label">输入 Token</span>
            <span class="stat-value">{{ usage.promptTokens }}</span>
          </div>
          <div class="stat-card">
            <span class="stat-label">输出 Token</span>
            <span class="stat-value">{{ usage.completionTokens }}</span>
          </div>
          <div class="stat-card cost">
            <span class="stat-label">估算成本</span>
            <span class="stat-value">{{ usage.costEstimated }}<em>元</em></span>
          </div>
        </div>
        <div class="usage-list">
          <div v-for="(stat, task) in usage.byTaskType" :key="task" class="usage-row">
            <strong>{{ taskTypeLabels[String(task)] ?? task }}</strong>
            <span class="usage-meta">
              {{ stat.calls }} 次 · {{ stat.promptTokens }} / {{ stat.completionTokens }} tokens · {{ stat.cost }} 元
            </span>
          </div>
        </div>
      </section>

      <section class="adv-section">
        <h3 class="ink-section-title">预算与保存</h3>
        <div class="adv-rows">
          <div class="adv-row">
            <span class="adv-label">月度预算</span>
            <n-input-number v-model:value="budgetForm.monthlyLimitYuan" :min="1" :step="10" size="small" style="width: 140px;" />
            <span class="adv-unit">元</span>
          </div>
          <div class="adv-row">
            <span class="adv-label">一级警戒</span>
            <n-input-number v-model:value="budgetForm.warnPercent1" :min="10" :max="99" size="small" style="width: 140px;" />
            <span class="adv-unit">%</span>
          </div>
          <div class="adv-row">
            <span class="adv-label">二级警戒</span>
            <n-input-number v-model:value="budgetForm.warnPercent2" :min="50" :max="200" size="small" style="width: 140px;" />
            <span class="adv-unit">%</span>
          </div>
          <div class="adv-row">
            <span class="adv-label">自动保存间隔</span>
            <n-input-number v-model:value="autoSaveMs" :min="500" :step="500" size="small" style="width: 140px;" />
            <span class="adv-unit">毫秒</span>
          </div>
        </div>
        <button class="btn adv-save" @click="saveSettings">保存</button>
      </section>

      <section v-if="settings" class="adv-section">
        <h3 class="ink-section-title">审稿阈值</h3>
        <div class="review-threshold">
          <span>emoji {{ settings.review.emojiPer100Chars.min }}~{{ settings.review.emojiPer100Chars.max }}/百字</span>
          <span>标题 ≤ {{ settings.review.titleMaxLength }} 字</span>
          <span>正文 ≤ {{ settings.review.bodyMaxLength }} 字</span>
          <span>标签 {{ settings.review.tagCount.min }}~{{ settings.review.tagCount.max }} 个</span>
          <span>钩子 ≥ {{ settings.review.titleHookScoreMin }} 分</span>
        </div>
      </section>

      <section class="adv-section">
        <h3 class="ink-section-title">清空记录</h3>
        <div class="adv-rows">
          <button class="btn danger" @click="resetDemo">清空全部创作记录</button>
        </div>
      </section>
    </div>
  </details>
</template>

<style scoped>
.provider-toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 14px;
}

.provider-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.provider-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 13px 16px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 12px 5px 11px / 11px 5px 12px 4px;
  background: rgba(255, 253, 247, 0.7);
  box-shadow:
    0 2px 0 #e7dcc6,
    0 8px 14px -10px rgba(96, 78, 48, 0.28);
  transition: border-color 0.2s, box-shadow 0.2s, transform 0.2s;
}

.provider-card:hover {
  border-color: #d4c7a9;
  box-shadow: 0 4px 12px rgba(96, 78, 48, 0.08);
}

.provider-card.active {
  border-color: #c8d6ce;
  background: linear-gradient(120deg, #f2f7f3, #fdfaf3 60%);
}

.provider-card.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 12px;
  bottom: 12px;
  width: 3px;
  border-radius: 2px;
  background: var(--vermilion);
}

.provider-dot {
  flex-shrink: 0;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #c9c1ae;
}

.provider-dot.ok {
  background: #5d8a68;
  box-shadow: 0 0 0 3px rgba(93, 138, 104, 0.14);
}

.provider-dot.err {
  background: #b84a3f;
  box-shadow: 0 0 0 3px rgba(184, 74, 63, 0.14);
}

.provider-dot.idle {
  background: #c9c1ae;
  box-shadow: 0 0 0 3px rgba(160, 150, 130, 0.12);
}

.provider-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.provider-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.provider-name {
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
}

.provider-current {
  font-size: 12px;
  font-weight: 600;
  color: #4f7f5e;
  background: #edf5ee;
  padding: 2px 9px;
  border-radius: 4px;
}

.provider-type {
  font-size: 13px;
  color: #7a878a;
}

.provider-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.pact {
  position: relative;
  padding: 4px 11px 4px 15px;
  border: 1px solid #d0bc94;
  border-radius: 3px 7px 4px 8px;
  background-image: var(--wood-grain), linear-gradient(180deg, #f8eed9, #ead9b7);
  background-color: #ead9b7;
  background-blend-mode: overlay, normal;
  color: #6b5638;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  box-shadow:
    0 2px 0 #c9ad82,
    inset 0 1px 0 rgba(255, 255, 255, 0.65);
  transition: transform 0.16s ease, filter 0.16s ease;
}

.pact::before {
  content: '';
  position: absolute;
  left: 5px;
  top: 50%;
  width: 3.5px;
  height: 3.5px;
  border-radius: 50%;
  background: #a58a5f;
  transform: translateY(-50%);
}

.pact:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.05);
}

.pact:disabled {
  opacity: 0.5;
  cursor: default;
}

.pact-primary {
  color: #8a3a2e;
  border-color: #d9b4a8;
  background-image: var(--cinnabar-grain), linear-gradient(180deg, #fbe9e2, #f3d5ca);
  background-color: #f3d5ca;
  background-blend-mode: overlay, normal;
}

.pact-danger {
  color: #a63d32;
}

.pact-danger:hover {
  color: #8f3128;
}

.provider-detail {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px 14px;
  margin-bottom: 16px;
  background: rgba(247, 242, 231, 0.7);
  border: 1px dashed var(--paper-line);
  border-radius: 8px;
}

.detail-row {
  display: flex;
  gap: 12px;
  font-size: 12px;
}

.detail-key {
  flex-shrink: 0;
  width: 66px;
  color: var(--ink-3);
}

.detail-val {
  flex: 1;
  color: var(--ink-2);
  word-break: break-all;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11.5px;
}

/* ---------------- 模型分级 ---------------- */
.model-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.model-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 12px 5px 11px / 11px 5px 12px 4px;
  background: rgba(255, 253, 247, 0.7);
  box-shadow:
    0 2px 0 #e7dcc6,
    0 8px 14px -10px rgba(96, 78, 48, 0.28);
  transition: border-color 0.2s, box-shadow 0.2s;
}

.model-row:hover {
  border-color: #d4c7a9;
  box-shadow: 0 4px 12px rgba(96, 78, 48, 0.08);
}

.model-task {
  flex-shrink: 0;
  width: 110px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.model-select,
.model-input {
  width: 190px;
}

/* ---------------- 高级设置 ---------------- */
.adv-section + .adv-section {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px dashed var(--paper-line);
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 12px;
  margin: 14px 0;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 14px 16px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 10px 5px 9px / 9px 5px 10px 4px;
  background: rgba(255, 253, 247, 0.65);
}

.stat-card.cost {
  background: linear-gradient(160deg, #fdf6e8, #fffdf8 60%);
  border-color: #ecdcbc;
}

.stat-label {
  font-size: 12px;
  color: var(--ink-3);
}

.stat-value {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0.3px;
  color: var(--ink);
  line-height: 1.2;
}

.stat-value em {
  font-style: normal;
  font-size: 12px;
  font-weight: 600;
  color: #b97f2a;
  margin-left: 4px;
}

.stat-sub {
  font-size: 11px;
  color: var(--ink-3);
}

.usage-list {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--paper-line);
  border-radius: 8px;
  overflow: hidden;
}

.usage-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  background: rgba(255, 253, 247, 0.6);
  border-bottom: 1px dashed var(--paper-line);
}

.usage-row:last-child {
  border-bottom: none;
}

.usage-row strong {
  font-size: 13px;
  color: var(--ink);
}

.usage-meta {
  font-size: 12px;
  color: var(--ink-3);
}

.adv-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-width: 460px;
  margin-top: 14px;
}

.adv-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--ink-2);
}

.adv-label {
  flex-shrink: 0;
  width: 110px;
}

.adv-unit {
  font-size: 12px;
  color: var(--ink-3);
}

.adv-save {
  margin-top: 16px;
}

.btn.danger {
  background: linear-gradient(180deg, #8f3128, #6b241c);
  border-color: #5a1e17;
  box-shadow: 0 2px 0 #5a1e17;
}

.review-threshold {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.review-threshold span {
  font-size: 12px;
  color: var(--ink-2);
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(247, 242, 231, 0.8);
  border: 1px solid var(--paper-line);
}
</style>