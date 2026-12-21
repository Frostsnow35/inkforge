<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useMessage } from 'naive-ui'
import { memoryApi, type MemoryItem } from '../api/modules/ops'
import InkIcon from '../components/icons/InkIcon.vue'
import EmptyState from '../components/common/EmptyState.vue'

const message = useMessage()
const memories = ref<MemoryItem[]>([])
const newCategory = ref('MANUAL')
const newContent = ref('')
const loading = ref(false)
const learning = ref(false)

const categoryLabels: Record<string, string> = {
  PREFERENCE: '喜欢',
  AVERSION: '不喜欢',
  DECISION: '采纳决策',
  CONCLUSION: '复盘结论',
  MANUAL: '手动添加',
}

const autoCount = computed(
  () => memories.value.filter(m => m.source === 'AGENT' && m.enabled).length,
)

async function load() {
  loading.value = true
  try {
    memories.value = await memoryApi.list()
  } finally {
    loading.value = false
  }
}

async function add() {
  if (!newContent.value.trim()) return
  await memoryApi.create({ category: newCategory.value, content: newContent.value })
  newContent.value = ''
  message.success('已添加')
  await load()
}

async function learn() {
  learning.value = true
  try {
    const result = await memoryApi.learn()
    message.success(
      result.learned > 0 ? `又记住 ${result.learned} 条` : '暂时没有新的偏好',
    )
    await load()
  } finally {
    learning.value = false
  }
}

async function disable(item: MemoryItem) {
  await memoryApi.disable(item.id)
  message.success('已停用（逻辑删除）')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="ink-page-head">
      <span class="ink-page-icon"><InkIcon name="memory" :size="24" /></span>
      <div class="ink-page-text">
        <span class="ink-page-title">创作记忆</span>
      </div>
    </div>

    <!-- 自动学习 -->
    <section class="ink-card auto-card">
      <div class="auto-left">
        <span class="auto-seal">学</span>
        <div class="auto-text">
          <span class="auto-title">墨坊在学你</span>
          <span class="auto-sub">改稿时自动记住 · 已自动记住 {{ autoCount }} 条</span>
        </div>
      </div>
      <button class="btn primary" :disabled="learning" @click="learn">
        <InkIcon name="spark" :size="15" />
        {{ learning ? '正在读你' : '了解我' }}
      </button>
    </section>

    <!-- 手动添加 -->
    <section class="ink-card card">
      <div class="add-row">
        <select v-model="newCategory" class="select">
          <option value="MANUAL">手动添加</option>
          <option value="PREFERENCE">喜欢</option>
          <option value="AVERSION">不喜欢</option>
          <option value="CONCLUSION">复盘结论</option>
        </select>
        <input
          v-model="newContent"
          class="content-input"
          placeholder="一条记忆，如：标题多用数字承诺，口语化表达"
          @keyup.enter="add"
        />
        <button class="btn primary" @click="add">
          <InkIcon name="plus" :size="15" />
          添加
        </button>
      </div>
    </section>

    <!-- 记忆列表 -->
    <section class="ink-card card">
      <EmptyState v-if="!memories.length" title="还没有长期记忆" />
      <div
        v-for="m in memories"
        :key="m.id"
        class="memory-row"
        :class="{ disabled: !m.enabled }"
      >
        <span class="category-tag" :class="m.category.toLowerCase()">
          {{ categoryLabels[m.category] ?? m.category }}
        </span>
        <span class="memory-content">{{ m.content }}</span>
        <span class="source-tag" :class="{ auto: m.source === 'AGENT' }">
          {{ m.source === 'AGENT' ? '自动' : '手动' }}
        </span>
        <span class="memory-meta">命中 {{ m.hitCount ?? 0 }}</span>
        <button v-if="m.enabled" class="btn tiny danger" @click="disable(m)">停用</button>
        <span v-else class="disabled-tag">已停用</span>
      </div>
    </section>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card {
  padding: 20px;
}

/* ---------------- 自动学习 ---------------- */
.auto-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px;
}

.auto-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.auto-seal {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  font-family: var(--serif);
  font-size: 19px;
  font-weight: 700;
  color: #fff6e9;
  background: linear-gradient(145deg, #c25a48, #a63d32);
  border: 2px solid #f0d9c4;
  border-radius: 7px;
  box-shadow:
    0 3px 0 #7f2e25,
    inset 0 0 0 2px rgba(255, 246, 233, 0.25);
  transform: rotate(-3deg);
}

.auto-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.auto-title {
  font-family: var(--serif);
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 1px;
  color: var(--ink);
}

.auto-sub {
  font-size: 13px;
  color: #7a878a;
}

/* ---------------- 手动添加 ---------------- */
.add-row {
  display: flex;
  gap: 10px;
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

.content-input {
  flex: 1;
  padding: 9px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 9px 5px 10px / 9px 5px 10px 4px;
  background: rgba(255, 253, 247, 0.82);
  box-shadow: inset 0 2px 4px rgba(90, 70, 40, 0.08);
  font-family: var(--serif);
  font-size: 14px;
  color: var(--ink);
  outline: none;
}

.content-input:focus {
  border-color: #b07a2e;
}

/* ---------------- 记忆列表 ---------------- */
.memory-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  border: 1px solid var(--paper-line);
  border-radius: 4px 11px 5px 10px / 10px 5px 11px 4px;
  margin-bottom: 8px;
  background: rgba(255, 253, 247, 0.72);
  box-shadow:
    0 2px 0 #e9dfc9,
    0 7px 12px -9px rgba(96, 78, 48, 0.24);
}

.memory-row.disabled {
  opacity: 0.45;
}

.category-tag {
  font-size: 12.5px;
  padding: 3px 10px;
  border-radius: 4px;
  background: #f0f5ff;
  color: #356a72;
  white-space: nowrap;
}

.category-tag.preference {
  background: #eef5ee;
  color: #4f7f5e;
}

.category-tag.aversion {
  background: #fdecea;
  color: #b84a3f;
}

.category-tag.decision {
  background: #f5f3ff;
  color: #7a5fa8;
}

.category-tag.conclusion {
  background: #eef5ee;
  color: #4f7f5e;
}

.category-tag.manual {
  background: #f3ecdf;
  color: #6b5638;
}

.memory-content {
  flex: 1;
  font-size: 14.5px;
  line-height: 1.6;
  color: #2c3a3f;
}

.source-tag {
  font-size: 12px;
  padding: 2px 8px;
  border: 1px solid var(--paper-line);
  border-radius: 4px;
  color: #7a878a;
  background: rgba(247, 242, 231, 0.6);
  white-space: nowrap;
}

.source-tag.auto {
  color: #b07a2e;
  border-color: #e8d3a8;
  background: #fff8e9;
}

.memory-meta {
  font-size: 12.5px;
  color: #7a878a;
  white-space: nowrap;
}

.disabled-tag {
  font-size: 12.5px;
  color: #a89c85;
}
</style>