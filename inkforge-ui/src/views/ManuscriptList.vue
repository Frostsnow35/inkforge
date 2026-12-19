<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NPopconfirm, NSelect, NSwitch, NTag } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import { manuscriptApi, type ManuscriptListItem } from '../api/modules/manuscript'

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
  { label: 'AI 审稿中', value: 'AI_REVIEWING' },
  { label: '待修改', value: 'TO_REVISE' },
  { label: '人工终审', value: 'FINAL_REVIEW' },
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
  AI_REVIEWING: 'AI 审稿中',
  TO_REVISE: '待修改',
  FINAL_REVIEW: '人工终审',
  PUBLISHED: '已发布',
  RETROED: '已复盘',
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
          style: 'cursor: pointer; color: #3370ff;',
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
      return h(
        NTag,
        { type: statusTagType[row.status] ?? 'default', size: 'small', bordered: false },
        () => statusLabel[row.status] ?? row.status,
      )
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

import { h } from 'vue'
</script>

<template>
  <div>
    <n-space justify="space-between" align="center" style="margin-bottom: 16px;">
      <n-space align="center">
        <n-select
          v-model:value="statusFilter"
          :options="statusOptions"
          :disabled="recycled"
          style="width: 160px;"
          placeholder="状态筛选"
        />
        <n-space align="center" :size="8">
          <span style="font-size: 13px; color: #8a9aa5;">回收站</span>
          <n-switch v-model:value="recycled" />
        </n-space>
      </n-space>
      <n-button type="primary" @click="createManuscript">新建稿件</n-button>
    </n-space>

    <n-data-table
      :columns="columns"
      :data="rows"
      :loading="loading"
      :bordered="false"
      :row-key="(row: ManuscriptListItem) => row.id"
    />

    <n-space justify="end" style="margin-top: 16px;">
      <n-button
        size="small"
        :disabled="page === 0"
        @click="page--; load()"
      >上一页</n-button>
      <span style="font-size: 13px; line-height: 28px; color: #8a9aa5;">
        共 {{ total }} 篇 · 第 {{ page + 1 }} 页
      </span>
      <n-button
        size="small"
        :disabled="(page + 1) * 10 >= total"
        @click="page++; load()"
      >下一页</n-button>
    </n-space>
  </div>
</template>