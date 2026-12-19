<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useMessage } from 'naive-ui'
import {
  NButton, NForm, NFormItem, NInput, NInputNumber, NModal, NPopconfirm,
  NSelect, NSwitch, NTab, NTabs, NTag, NCard, NSpace, NDescriptions,
  NDescriptionsItem, NEmpty,
} from 'naive-ui'
import {
  providerApi, modelConfigApi, usageApi, settingsApi,
  type ProviderItem, type ProviderUpsertRequest, type ModelConfigItem,
  type UsageSummary, type TokenUsageRecord, type SettingsView,
} from '../api/modules/settings'

const message = useMessage()

// ---------------- Provider 管理（F-1/F-2/F-3） ----------------
const providers = ref<ProviderItem[]>([])
const showProviderModal = ref(false)
const editingProviderId = ref<number | null>(null)
const providerForm = reactive<ProviderUpsertRequest>({
  name: '', providerType: 'ZHIPU', baseUrl: 'https://open.bigmodel.cn/api/paas',
  apiKey: '', models: [], backup: false,
})
const providerTypeOptions = [
  { label: '智谱 GLM', value: 'ZHIPU' },
  { label: 'DeepSeek', value: 'DEEPSEEK' },
  { label: '通义 DashScope', value: 'DASHSCOPE' },
]
const testingId = ref<number | null>(null)

async function loadProviders() {
  providers.value = await providerApi.list()
}

function openCreate() {
  editingProviderId.value = null
  Object.assign(providerForm, {
    name: '', providerType: 'ZHIPU', baseUrl: 'https://open.bigmodel.cn/api/paas',
    apiKey: '', models: [], backup: false,
  })
  showProviderModal.value = true
}

function openEdit(p: ProviderItem) {
  editingProviderId.value = p.id
  Object.assign(providerForm, {
    name: p.name, providerType: p.providerType, baseUrl: p.baseUrl,
    apiKey: '', models: [...p.models], backup: p.backup,
  })
  showProviderModal.value = true
}

async function saveProvider() {
  if (editingProviderId.value === null) {
    await providerApi.create({ ...providerForm })
    message.success('Provider 已配置（Key 已加密入库）')
  } else {
    const body = { ...providerForm }
    if (!body.apiKey) delete body.apiKey // 省略 = 不变更 Key
    await providerApi.update(editingProviderId.value, body)
    message.success('已更新')
  }
  showProviderModal.value = false
  await loadProviders()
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

// ---------------- 模型分级（F-4） ----------------
const modelConfigs = ref<ModelConfigItem[]>([])

async function loadModelConfigs() {
  modelConfigs.value = await modelConfigApi.list()
}

async function saveModelConfig(item: ModelConfigItem) {
  await modelConfigApi.update(item.taskType, {
    providerId: item.providerId, modelName: item.modelName,
  })
  message.success(`已保存 ${item.taskType} 档位（即时生效）`)
  await loadModelConfigs()
}

// ---------------- 用量（H-2 雏形） ----------------
const usage = ref<UsageSummary | null>(null)
const usageRecords = ref<TokenUsageRecord[]>([])

async function loadUsage() {
  usage.value = await usageApi.summary()
  const records = await usageApi.records(0, 10)
  usageRecords.value = records.content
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

onMounted(async () => {
  await Promise.all([loadProviders(), loadModelConfigs(), loadUsage(), loadSettings()])
})

const taskTypeLabels: Record<string, string> = {
  WRITER: '写作（强模型）', EDITOR: '审稿（轻模型）', PLANNER: '选题策划',
  RETRO: '复盘', REVISE: '改稿', EMBEDDING: '向量化',
}
const providerTypeLabels: Record<string, string> = {
  ZHIPU: '智谱 GLM', DEEPSEEK: 'DeepSeek', DASHSCOPE: '通义 DashScope',
}
</script>

<template>
  <n-tabs type="line" animated>
    <!-- ============ Provider 管理 ============ -->
    <n-tab name="providers" tab="Provider 管理">
      <n-space justify="end" style="margin-bottom: 12px;">
        <n-button type="primary" @click="openCreate">新增 Provider</n-button>
      </n-space>
      <n-empty v-if="!providers.length" description="还没有配置 Provider，点击右上角新增" />
      <n-space v-else vertical :size="12">
        <n-card v-for="p in providers" :key="p.id" size="small">
          <n-space justify="space-between" align="center">
            <n-space vertical :size="4">
              <n-space align="center" :size="8">
                <strong>{{ p.name }}</strong>
                <n-tag size="small" :bordered="false">{{ providerTypeLabels[p.providerType] ?? p.providerType }}</n-tag>
                <n-tag v-if="p.active" size="small" type="success" :bordered="false">当前使用</n-tag>
                <n-tag size="small" :bordered="false">{{ p.backup ? '备用' : '主力' }}</n-tag>
                <n-tag
                  size="small" :bordered="false"
                  :type="p.lastTestOk === null ? 'default' : p.lastTestOk ? 'success' : 'error'"
                >
                  {{ p.lastTestOk === null ? '未测试' : p.lastTestOk ? '连通正常' : '连通失败' }}
                </n-tag>
              </n-space>
              <span style="font-size: 12px; color: #8a9aa5;">
                {{ p.baseUrl }} · Key 尾号 ****{{ p.apiKeyTail }} · 模型：{{ p.models.join(' / ') || '未配置' }}
              </span>
            </n-space>
            <n-space>
              <n-button size="small" :loading="testingId === p.id" @click="testProvider(p)">测试连通</n-button>
              <n-button v-if="!p.active" size="small" type="primary" ghost @click="activate(p)">设为当前</n-button>
              <n-button size="small" @click="openEdit(p)">编辑</n-button>
              <n-popconfirm @positive-click="removeProvider(p)">
                <template #trigger>
                  <n-button size="small" quaternary type="error">删除</n-button>
                </template>
                删除后不可恢复（被模型分级引用时会被拒绝），确认？
              </n-popconfirm>
            </n-space>
          </n-space>
        </n-card>
      </n-space>

      <n-modal
        v-model:show="showProviderModal" preset="card" style="width: 520px;"
        :title="editingProviderId === null ? '新增 Provider' : '编辑 Provider'"
      >
        <n-form label-placement="left" label-width="90">
          <n-form-item label="名称">
            <n-input v-model:value="providerForm.name" placeholder="如：智谱主" />
          </n-form-item>
          <n-form-item label="类型">
            <n-select v-model:value="providerForm.providerType" :options="providerTypeOptions" />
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
          <n-form-item label="模型清单">
            <n-select
              v-model:value="providerForm.models" tag filterable multiple
              :options="[]" placeholder="输入模型名后回车，如 glm-4-flash"
            />
          </n-form-item>
          <n-form-item label="备用">
            <n-switch v-model:value="providerForm.backup" />
          </n-form-item>
        </n-form>
        <n-space justify="end">
          <n-button @click="showProviderModal = false">取消</n-button>
          <n-button type="primary" @click="saveProvider">保存</n-button>
        </n-space>
      </n-modal>
    </n-tab>

    <!-- ============ 模型分级 ============ -->
    <n-tab name="models" tab="模型分级">
      <p style="color: #8a9aa5; font-size: 13px; margin: 0 0 12px;">
        按任务档位分配 Provider 与模型；修改保存后即时生效（下次调用即用新配置）。
      </p>
      <n-space vertical :size="10">
        <n-card v-for="item in modelConfigs" :key="item.taskType" size="small">
          <n-space justify="space-between" align="center">
            <n-space align="center" :size="12">
              <strong style="width: 110px;">{{ taskTypeLabels[item.taskType] ?? item.taskType }}</strong>
              <n-select
                v-model:value="item.providerId" size="small" style="width: 200px;"
                :options="providers.map(p => ({ label: p.name, value: p.id }))"
                placeholder="选择 Provider"
              />
              <n-input v-model:value="item.modelName" size="small" style="width: 200px;" placeholder="模型名" />
            </n-space>
            <n-button size="small" type="primary" @click="saveModelConfig(item)">保存</n-button>
          </n-space>
        </n-card>
      </n-space>
    </n-tab>

    <!-- ============ 用量 ============ -->
    <n-tab name="usage" tab="用量">
      <template v-if="usage">
        <n-descriptions bordered :column="4" size="small" style="margin-bottom: 16px;">
          <n-descriptions-item label="总调用">{{ usage.totalCalls }}（失败 {{ usage.failedCalls }}）</n-descriptions-item>
          <n-descriptions-item label="输入 Token">{{ usage.promptTokens }}</n-descriptions-item>
          <n-descriptions-item label="输出 Token">{{ usage.completionTokens }}</n-descriptions-item>
          <n-descriptions-item label="估算成本">{{ usage.costEstimated }} 元</n-descriptions-item>
        </n-descriptions>
        <n-space vertical :size="8">
          <n-card v-for="(stat, task) in usage.byTaskType" :key="task" size="small">
            <n-space justify="space-between">
              <strong>{{ taskTypeLabels[String(task)] ?? task }}</strong>
              <span style="font-size: 12px; color: #8a9aa5;">
                {{ stat.calls }} 次调用 · 输入 {{ stat.promptTokens }} / 输出 {{ stat.completionTokens }} · {{ stat.cost }} 元
              </span>
            </n-space>
          </n-card>
        </n-space>
        <n-card title="最近调用" size="small" style="margin-top: 16px;">
          <n-space vertical :size="6">
            <div
              v-for="rec in usageRecords" :key="rec.id"
              style="font-size: 12px; display: flex; justify-content: space-between;"
            >
              <span>
                <n-tag size="tiny" :bordered="false" :type="rec.callStatus === 'SUCCESS' ? 'success' : 'error'">
                  {{ rec.callStatus }}
                </n-tag>
                {{ taskTypeLabels[rec.taskType] ?? rec.taskType }} · {{ rec.model }}
                （in {{ rec.promptTokens }} / out {{ rec.completionTokens }}）
              </span>
              <span style="color: #8a9aa5;">
                {{ rec.durationMs }}ms · {{ rec.costEstimated }} 元 · {{ new Date(rec.createdAt).toLocaleString('zh-CN', { hour12: false }) }}
              </span>
            </div>
          </n-space>
        </n-card>
      </template>
    </n-tab>

    <!-- ============ 运行时配置 ============ -->
    <n-tab name="runtime" tab="运行时配置">
      <n-space vertical :size="16" style="max-width: 520px;">
        <n-card title="预算（H-3，即时生效）" size="small">
          <n-form label-placement="left" label-width="140" size="small">
            <n-form-item label="月度预算（元）">
              <n-input-number v-model:value="budgetForm.monthlyLimitYuan" :min="1" :step="10" />
            </n-form-item>
            <n-form-item label="一级警戒（%）">
              <n-input-number v-model:value="budgetForm.warnPercent1" :min="10" :max="99" />
            </n-form-item>
            <n-form-item label="二级警戒（%）">
              <n-input-number v-model:value="budgetForm.warnPercent2" :min="50" :max="200" />
            </n-form-item>
          </n-form>
        </n-card>
        <n-card title="自动保存间隔" size="small">
          <n-form label-placement="left" label-width="140" size="small">
            <n-form-item label="间隔（毫秒）">
              <n-input-number v-model:value="autoSaveMs" :min="500" :step="500" />
            </n-form-item>
          </n-form>
        </n-card>
        <n-card title="审稿阈值（只读）" size="small">
          <template v-if="settings">
            <p style="font-size: 12px; color: #8a9aa5; margin: 0 0 8px;">{{ settings.review.source }}</p>
            <span style="font-size: 13px;">
              emoji {{ settings.review.emojiPer100Chars.min }}~{{ settings.review.emojiPer100Chars.max }}/百字 ·
              标题≤{{ settings.review.titleMaxLength }}字 · 正文≤{{ settings.review.bodyMaxLength }}字 ·
              标签 {{ settings.review.tagCount.min }}~{{ settings.review.tagCount.max }}个 ·
              钩子≥{{ settings.review.titleHookScoreMin }}分
            </span>
          </template>
        </n-card>
        <n-button type="primary" @click="saveSettings">保存运行时配置</n-button>
      </n-space>
    </n-tab>
  </n-tabs>
</template>