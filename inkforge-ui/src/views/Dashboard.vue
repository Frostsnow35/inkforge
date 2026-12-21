<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent, GridComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { apiGet } from '../api/http'
import InkIcon from '../components/icons/InkIcon.vue'
import EmptyState from '../components/common/EmptyState.vue'

echarts.use([BarChart, LineChart, TitleComponent, TooltipComponent, GridComponent, LegendComponent, CanvasRenderer])

/** 图表统一配色：与墨坊设计系统一致 */
const chartBase = {
  color: ['#356a72', '#d99a3e', '#5d8a68', '#b84a3f', '#8a979a'],
  backgroundColor: 'transparent',
  textStyle: { color: '#475569' },
  grid: { left: 16, right: 24, top: 56, bottom: 16, containLabel: true },
}

/** 集中管理图表实例：窗口缩放时自适应，离开页面时释放 */
const chartInstances: echarts.ECharts[] = []

function mountChart(el: HTMLElement, option: echarts.EChartsCoreOption) {
  const instance = echarts.init(el)
  instance.setOption(option)
  chartInstances.push(instance)
}

function onResize() {
  chartInstances.forEach(chart => chart.resize())
}

const trendChart = ref<HTMLElement | null>(null)
const rankChart = ref<HTMLElement | null>(null)
const costChart = ref<HTMLElement | null>(null)
const empty = ref(false)
const failed = ref(false)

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
      mountChart(trendChart.value, {
        ...chartBase,
        title: { text: '发布效果趋势', textStyle: { fontSize: 17 } },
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
      mountChart(rankChart.value, {
        ...chartBase,
        title: { text: '选题表现排行（互动加权分）', textStyle: { fontSize: 17 } },
        tooltip: {},
        xAxis: { type: 'value' },
        yAxis: { type: 'category', data: ranking.map(r => r.topicName).reverse() },
        series: [{ type: 'bar', data: ranking.map(r => r.score).reverse() }],
      })
    }
    if (costChart.value && costs.length) {
      mountChart(costChart.value, {
        ...chartBase,
        title: { text: 'Token 成本趋势（元）', textStyle: { fontSize: 17 } },
        tooltip: { trigger: 'axis' },
        xAxis: { type: 'category', data: costs.map(c => c.date) },
        yAxis: { type: 'value' },
        series: [{ type: 'line', data: costs.map(c => c.cost), smooth: true }],
      })
    }
  } catch {
    failed.value = true
  }
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  chartInstances.forEach(chart => chart.dispose())
  chartInstances.length = 0
})
</script>

<template>
  <div class="page">
    <div class="ink-page-head">
      <span class="ink-page-icon"><InkIcon name="dashboard" :size="24" /></span>
      <div class="ink-page-text">
        <span class="ink-page-title">数据复盘</span>

      </div>
    </div>

    <EmptyState
      v-if="empty || failed"
      :title="failed ? '暂时无法读取发布数据' : '还没有发布数据'"

    />
    <div v-show="!empty && !failed" class="grid">
      <div ref="trendChart" class="ink-card chart" />
      <div ref="rankChart" class="ink-card chart" />
      <div ref="costChart" class="ink-card chart" />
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
  border-radius: 14px;
  padding: 14px 16px;
  transition: box-shadow 0.22s ease, border-color 0.22s ease;
}

.chart::before {
  display: none;
}

.chart:hover {
  border-color: #dbe4f2;
  box-shadow: 0 6px 18px rgba(16, 24, 40, 0.08);
}

.empty {
  padding: 80px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}
</style>