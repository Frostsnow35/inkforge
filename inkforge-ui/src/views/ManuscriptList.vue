<script setup lang="ts">
import { h, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NPopconfirm, NSelect, NSwitch, NTag } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import { manuscriptApi, type ManuscriptListItem } from '../api/modules/manuscript'
import InkIcon from '../components/icons/InkIcon.vue'
import EmptyState from '../components/common/EmptyState.vue'

const router = useRouter()

const loading = ref(false)
const recycled = ref(false)
const statusFilter = ref<string | null>(null)
const page = ref(0)
const total = ref(0)
const rows = ref<ManuscriptListItem[]>([])
const PAGE_SIZE = 10

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '草稿', value: 'DRAFT' },
  { label: 'AI 试读中', value: 'AI_REVIEWING' },
  { label: '可继续修改', value: 'TO_REVISE' },
  { label: '作者确认', value: 'FINAL_REVIEW' },
  { label: '已发布', value: 'PUBLISHED' },
  { label: '已复盘', value: 'RETROED' },
]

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

/** 状态圆点：让表格一眼可扫读状态层级 */
const statusDotColor: Record<string, string> = {
  DRAFT: '#94a3b8',
  AI_REVIEWING: '#356a72',
  TO_REVISE: '#f59e0b',
  FINAL_REVIEW: '#8b5cf6',
  PUBLISHED: '#10b981',
  RETROED: '#10b981',
}

async function load() {
  loading.value = true
  try {
    const result = await manuscriptApi.list({
      status: statusFilter.value || undefined,
      recycled: recycled.value,
      page: page.value,
      size: PAGE_SIZE,
    })
    rows.value = result.content
    total.value = result.totalElements
  } finally {
    loading.value = false
  }
}

async function createManuscript() {
  const created = await manuscriptApi.create()
  router.push(`/manuscripts/${created.id}`)
}

async function remove(item: ManuscriptListItem) {
  await manuscriptApi.moveToRecycleBin(item.id)
  await load()
}

async function restore(item: ManuscriptListItem) {
  await manuscriptApi.restore(item.id)
  await load()
}

watch([recycled, statusFilter], () => {
  page.value = 0
  load()
})

onMounted(load)

const columns: DataTableColumns<ManuscriptListItem> = [
  {
    title: '标题',
    key: 'title',
    render(row) {
      const text = row.title && row.title.trim() ? row.title : '（未命名稿件）'
      return h(
        'a',
        {
          style: 'cursor: pointer; color: #356a72; font-weight: 600;',
          onClick: () => router.push(`/manuscripts/${row.id}`),
        },
        text,
      )
    },
  },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render(row) {
      return h('span', { style: 'display: inline-flex; align-items: center; gap: 6px;' }, [
        h('span', {
          style: `width: 7px; height: 7px; border-radius: 50%; background: ${
            statusDotColor[row.status] ?? '#94a3b8'
          };`,
        }),
        h(
          NTag,
          { type: statusTagType[row.status] ?? 'default', size: 'small', bordered: false },
          () => statusLabel[row.status] ?? row.status,
        ),
      ])
    },
  },
  {
    title: '最近更新',
    key: 'updatedAt',
    width: 170,
    render(row) {
      return new Date(row.updatedAt).toLocaleString('zh-CN', { hour12: false })
    },
  },
  {
    title: '剩余保留天数',
    key: 'daysLeft',
    width: 120,
    render(row) {
      return row.daysLeft === null || row.daysLeft === undefined
        ? '-'
        : `${row.daysLeft} 天`
    },
  },
  {
    title: '操作',
    key: 'actions',
    width: 140,
    render(row) {
      return recycled.value
        ? h(
            NButton,
            { size: 'small', onClick: () => restore(row) },
            () => '恢复',
          )
        : h(
            NPopconfirm,
            { onPositiveClick: () => remove(row) },
            {
              trigger: () =>
                h(NButton, { size: 'small', quaternary: true, type: 'error' }, () => '删除'),
              default: () => '移入回收站？（保留 30 天，可恢复）',
            },
          )
    },
  },
]
</script>

<template>
  <div class="page">
    <div class="page-head-row">
      <div class="ink-page-head">
        <span class="ink-page-icon"><InkIcon name="manuscript" :size="24" /></span>
        <div class="ink-page-text">
          <span class="ink-page-title">我的稿件</span>
        </div>
      </div>
      <span class="head-spacer" />
      <n-button type="primary" @click="createManuscript">
        <span class="btn-ico"><InkIcon name="plus" :size="15" /></span>
        新建稿件
      </n-button>
    </div>


    <section class="ink-card list-card">
      <div class="list-toolbar">
        <n-select
          v-model:value="statusFilter"
          :options="statusOptions"
          :disabled="recycled"
          style="width: 168px;"
          placeholder="状态筛选"
        />
        <span class="head-spacer" />
        <div class="recycle-toggle">
          <InkIcon name="memory" :size="15" />
          <span class="ink-hint">回收站</span>
          <n-switch v-model:value="recycled" />
        </div>
      </div>

      <n-data-table
        :columns="columns"
        :data="rows"
        :loading="loading"
        :bordered="false"
        :row-key="(row: ManuscriptListItem) => row.id"
      >
        <template #empty>
          <EmptyState title="还没有稿件" />
        </template>
      </n-data-table>

      <div class="pager">
        <n-button size="small" :disabled="page === 0" @click="page--; load()">上一页</n-button>
        <span class="pager-text">共 {{ total }} 篇 · 第 {{ page + 1 }} 页</span>
        <n-button
          size="small"
          :disabled="(page + 1) * 10 >= total"
          @click="page++; load()"
        >下一页</n-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.page-head-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.page-head-row .ink-page-head {
  margin-bottom: 0;
}

.head-spacer {
  flex: 1;
}

.btn-ico {
  display: inline-flex;
  margin-right: 5px;
}

.list-card {
  padding: 18px 20px 16px;
}

.list-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.recycle-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: #a6b2c2;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 16px;
}

.pager-text {
  font-size: 13px;
  line-height: 28px;
  color: #94a3b8;
}

.list-card :deep(.n-data-table-tr) {
  transition: transform 0.18s ease;
}

.list-card :deep(.n-data-table-tr:hover) {
  transform: translateX(2px);
}

.list-card :deep(.n-data-table-th) {
  background: transparent;
  color: #5a4a2f;
  font-family: var(--serif);
  font-weight: 700;
  font-size: 14px;
  letter-spacing: 1px;
  border-bottom: 2px solid #d8c9a8;
}

.list-card :deep(.n-data-table-td) {
  color: #3f4c4f;
  font-size: 14px;
  border-bottom: 1px dashed #e8deca;
}

.list-card :deep(.n-data-table-tr:hover .n-data-table-td) {
  background: #f7faff;
}
</style>