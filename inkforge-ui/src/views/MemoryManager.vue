<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useMessage } from 'naive-ui'
import { memoryApi, type MemoryItem } from '../api/modules/ops'

const message = useMessage()
const memories = ref<MemoryItem[]>([])
const newCategory = ref('MANUAL')
const newContent = ref('')
const loading = ref(false)

const categoryLabels: Record<string, string> = {
  PREFERENCE: '写作偏好',
  DECISION: '采纳决策',
  CONCLUSION: '复盘结论',
  MANUAL: '手动偏好',
}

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

async function disable(item: MemoryItem) {
  await memoryApi.disable(item.id)
  message.success('已停用（逻辑删除）')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <section class="card">
      <div class="add-row">
        <select v-model="newCategory" class="select">
          <option value="MANUAL">手动偏好</option>
          <option value="PREFERENCE">写作偏好</option>
          <option value="CONCLUSION">复盘结论</option>
        </select>
        <input
          v-model="newContent"
          class="content-input"
          placeholder="一条记忆，如：标题多用数字承诺，口语化表达"
          @keyup.enter="add"
        />
        <button class="btn primary" @click="add">添加</button>
      </div>
    </section>

    <section class="card">
      <div v-if="!memories.length" class="empty">还没有长期记忆</div>
      <div
        v-for="m in memories"
        :key="m.id"
        class="memory-row"
        :class="{ disabled: !m.enabled }"
      >
        <span class="category-tag">{{ categoryLabels[m.category] ?? m.category }}</span>
        <span class="memory-content">{{ m.content }}</span>
        <span class="memory-meta">命中 {{ m.hitCount ?? 0 }} · {{ m.source }}</span>
        <button v-if="m.enabled" class="btn tiny danger" @click="disable(m)">停用</button>
        <span v-else class="disabled-tag">已停用</span>
      </div>
    </section>
  </div>
</template>

<script lang="ts">
import { NEmpty } from 'naive-ui'
export default { components: { NEmpty } }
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

.add-row {
  display: flex;
  gap: 10px;
}

.select {
  padding: 8px 12px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 13px;
  outline: none;
}

.content-input {
  flex: 1;
  padding: 8px 14px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  font-size: 13px;
  outline: none;
}

.content-input:focus {
  border-color: #3370ff;
}

.btn.primary {
  border: none;
  border-radius: 8px;
  padding: 8px 18px;
  background: #3370ff;
  color: #fff;
  cursor: pointer;
}

.btn.tiny {
  border: none;
  border-radius: 8px;
  padding: 4px 12px;
  font-size: 12px;
  background: transparent;
  color: #ef4444;
  cursor: pointer;
}

.memory-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border: 1px solid #e9edf2;
  border-radius: 10px;
  margin-bottom: 8px;
}

.memory-row.disabled {
  opacity: 0.45;
}

.category-tag {
  font-size: 11px;
  padding: 3px 10px;
  border-radius: 999px;
  background: #f0f5ff;
  color: #3370ff;
  white-space: nowrap;
}

.memory-content {
  flex: 1;
  font-size: 13px;
  color: #1f2d3d;
}

.memory-meta {
  font-size: 11px;
  color: #94a3b8;
  white-space: nowrap;
}

.disabled-tag {
  font-size: 11px;
  color: #cbd5e1;
}

.empty {
  padding: 40px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}
</style>