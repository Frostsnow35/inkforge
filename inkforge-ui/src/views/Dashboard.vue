<script setup lang="ts">
import { onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { apiGet } from '../api/http'

const trendChart = ref<HTMLElement | null>(null)
const rankChart = ref<HTMLElement | null>(null)
const costChart = ref<HTMLElement | null>(null)
const empty = ref(false)

async function load() {
  try {
    const trends = await apiGet<
      { manuscriptId: number; publishedAt: string; read: number; like: number }[]
    >('/api/dashboard/trends')
    const ranking = await apiGet<
      { topicName: string; read: number; score: number }[]
    >('/api/dashboard/topic-ranking')
    const costs = await apiGet<{ date: string; cost: number; calls: number }[]>(
      '/api/dashboard/cost-trend',
    )

    if (!trends.length && !ranking.length && !costs.length) {
      empty.value = true
      return
    }

    if (trendChart.value) {
      echarts.init(trendChart.value).setOption({
        title: { text: '发布效果趋势', textStyle: { fontSize: 14 } },
        tooltip: { trigger: 'axis' },
        xAxis: { type: 'category', data: trends.map(t => t.publishedAt.slice(5, 10)) },
        yAxis: { type: 'value' },
        series: [
          { name: '阅读', type: 'line', data: trends.map(t => t.read), smooth: true },
          { name: '点赞', type: 'line', data: trends.map(t => t.like), smooth: true },
        ],
      })
    }
    if (rankChart.value && ranking.length) {
      echarts.init(rankChart.value).setOption({
        title: { text: '选题表现排行（互动加权分）', textStyle: { fontSize: 14 } },
        tooltip: {},
        xAxis: { type: 'value' },
        yAxis: { type: 'category', data: ranking.map(r => r.topicName).reverse() },
        series: [{ type: 'bar', data: ranking.map(r => r.score).reverse() }],
      })
    }
    if (costChart.value && costs.length) {
      echarts.init(costChart.value).setOption({
        title: { text: 'Token 成本趋势（元）', textStyle: { fontSize: 14 } },
        tooltip: { trigger: 'axis' },
        xAxis: { type: 'category', data: costs.map(c => c.date) },
        yAxis: { type: 'value' },
        series: [{ type: 'line', data: costs.map(c => c.cost), smooth: true }],
      })
    }
  } catch {
    empty.value = true
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div v-if="empty" class="empty">暂无数据——发布稿件并录入数据后这里会出现图表</div>
    <div v-show="!empty" class="grid">
      <div ref="trendChart" class="chart" />
      <div ref="rankChart" class="chart" />
      <div ref="costChart" class="chart" />
    </div>
  </div>
</template>

<style scoped>
.page {
  min-height: 400px;
}

.grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 16px;
}

.chart {
  height: 320px;
  background: #fff;
  border: 1px solid #e9edf2;
  border-radius: 12px;
  padding: 12px;
}

.empty {
  padding: 80px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}
</style>