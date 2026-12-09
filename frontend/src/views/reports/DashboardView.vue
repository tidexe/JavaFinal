<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

import { getReportSummary } from '@/api/report'
import { daysAgoString, formatMoney, todayString } from '@/utils/format'

echarts.use([
  LineChart,
  BarChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  TitleComponent,
  CanvasRenderer,
])

const loading = ref(false)
const summary = ref(null)
const range = ref([daysAgoString(29), todayString()])

const trendRef = ref(null)
const categoryRef = ref(null)
const topBooksRef = ref(null)

let trendChart = null
let categoryChart = null
let topBooksChart = null

const shortcuts = [
  { text: 'Last 7 days', value: () => dateRange(6) },
  { text: 'Last 30 days', value: () => dateRange(29) },
  { text: 'Last 90 days', value: () => dateRange(89) },
]

function dateRange(days) {
  const end = new Date()
  const start = new Date()
  start.setDate(start.getDate() - days)
  return [start, end]
}

async function loadSummary() {
  loading.value = true
  try {
    const params = {}
    if (Array.isArray(range.value) && range.value.length === 2) {
      params.from = range.value[0]
      params.to = range.value[1]
    }
    summary.value = await getReportSummary(params)
    await nextTick()
    renderCharts()
  } catch {
    summary.value = null
  } finally {
    loading.value = false
  }
}

function renderCharts() {
  if (!summary.value) return
  renderTrend(summary.value.borrowTrend || [])
  renderCategory(summary.value.categoryDistribution || [])
  renderTopBooks(summary.value.topBooks || [])
}

function renderTrend(points) {
  if (!trendRef.value) return
  if (!trendChart) trendChart = echarts.init(trendRef.value)
  trendChart.setOption(
    {
      color: ['#2f5d50', '#c9a35c'],
      tooltip: { trigger: 'axis' },
      legend: { data: ['Borrowed', 'Returned'], right: 0, top: 0, itemWidth: 12, itemHeight: 8 },
      grid: { left: 12, right: 18, top: 38, bottom: 8, containLabel: true },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: points.map((point) => point.date.slice(5)),
        axisLine: { lineStyle: { color: '#dfe7e3' } },
        axisLabel: { color: '#7b8a85', fontSize: 11 },
        axisTick: { show: false },
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#7b8a85', fontSize: 11 },
        splitLine: { lineStyle: { color: '#eef3f1' } },
      },
      series: [
        {
          name: 'Borrowed',
          type: 'line',
          smooth: true,
          symbol: 'none',
          areaStyle: { opacity: 0.12 },
          data: points.map((point) => point.borrowCount),
        },
        {
          name: 'Returned',
          type: 'line',
          smooth: true,
          symbol: 'none',
          data: points.map((point) => point.returnCount),
        },
      ],
    },
    true
  )
}

function renderCategory(items) {
  if (!categoryRef.value) return
  if (!categoryItems(items)) return
  if (!categoryChart) categoryChart = echarts.init(categoryRef.value)
  categoryChart.setOption(
    {
      color: ['#2f5d50', '#5a8178', '#8fada6', '#c9a35c', '#d9bf86', '#8c9f99', '#b7c8c2', '#e0e8e4'],
      tooltip: { trigger: 'item', formatter: '{b}: {c} titles ({d}%)' },
      legend: {
        orient: 'vertical',
        right: 4,
        top: 'middle',
        textStyle: { color: '#5c6b66', fontSize: 11 },
        itemWidth: 10,
        itemHeight: 10,
      },
      series: [
        {
          name: 'Titles',
          type: 'pie',
          radius: ['45%', '70%'],
          center: ['38%', '50%'],
          itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
          label: { show: false },
          data: items.map((item) => ({ name: item.categoryName, value: item.bookCount })),
        },
      ],
    },
    true
  )
}

function categoryItems(items) {
  return items.length > 0
}

function renderTopBooks(items) {
  if (!topBooksRef.value) return
  if (!items.length) return
  if (!topBooksChart) topBooksChart = echarts.init(topBooksRef.value)
  topBooksChart.setOption(
    {
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
      grid: { left: 8, right: 34, top: 8, bottom: 8, containLabel: true },
      xAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#7b8a85', fontSize: 11 },
        splitLine: { lineStyle: { color: '#eef3f1' } },
      },
      yAxis: {
        type: 'category',
        inverse: true,
        data: items.map((item) => item.title),
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: {
          color: '#3d4a46',
          fontSize: 12,
          width: 170,
          overflow: 'truncate',
        },
      },
      series: [
        {
          name: 'Loans',
          type: 'bar',
          barWidth: 14,
          itemStyle: { color: '#2f5d50', borderRadius: [0, 4, 4, 0] },
          label: { show: true, position: 'right', color: '#5c6b66', fontSize: 11 },
          data: items.map((item) => item.borrowCount),
        },
      ],
    },
    true
  )
}

function resizeCharts() {
  trendChart?.resize()
  categoryChart?.resize()
  topBooksChart?.resize()
}

onMounted(() => {
  loadSummary()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  trendChart?.dispose()
  categoryChart?.dispose()
  topBooksChart?.dispose()
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>Dashboard</h1>
        <p>Library activity, stock and overdue exposure at a glance.</p>
      </div>
      <div class="range-controls">
        <el-date-picker
          v-model="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="From"
          end-placeholder="To"
          :shortcuts="shortcuts"
          unlink-panels
          @change="loadSummary"
        />
        <el-button :loading="loading" @click="loadSummary">Refresh</el-button>
      </div>
    </header>

    <div v-if="summary" class="stat-grid">
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">Titles</span>
          <strong class="stat-value">{{ summary.totalBooks }}</strong>
          <span class="stat-hint">in the catalogue</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">Copies on shelf</span>
          <strong class="stat-value">{{ summary.totalAvailable }}</strong>
          <span class="stat-hint">available to lend</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">Readers</span>
          <strong class="stat-value">{{ summary.totalReaders }}</strong>
          <span class="stat-hint">registered members</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">Active loans</span>
          <strong class="stat-value">{{ summary.activeBorrows }}</strong>
          <span class="stat-hint">checked out now</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat danger">
        <div class="stat-body">
          <span class="stat-label">Overdue</span>
          <strong class="stat-value">{{ summary.overdueBorrows }}</strong>
          <span class="stat-hint">loans past due</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">Unpaid fines</span>
          <strong class="stat-value">¥{{ formatMoney(summary.unpaidFineTotal) }}</strong>
          <span class="stat-hint">outstanding charges</span>
        </div>
      </el-card>
    </div>

    <el-skeleton v-else :rows="3" animated />

    <el-card shadow="never" class="section-card chart-card">
      <template #header>
        <div class="chart-head">
          <strong>Borrow vs return</strong>
          <span class="muted">Daily loans in the selected range</span>
        </div>
      </template>
      <div ref="trendRef" class="chart chart-trend" />
    </el-card>

    <div class="chart-grid">
      <el-card shadow="never" class="section-card chart-card">
        <template #header>
          <div class="chart-head">
            <strong>Catalogue by category</strong>
            <span class="muted">Titles per category</span>
          </div>
        </template>
        <div v-if="summary && summary.categoryDistribution.length" ref="categoryRef" class="chart chart-square" />
        <el-empty v-else description="No categories yet" :image-size="80" />
      </el-card>

      <el-card shadow="never" class="section-card chart-card">
        <template #header>
          <div class="chart-head">
            <strong>Most borrowed</strong>
            <span class="muted">Top titles in the selected range</span>
          </div>
        </template>
        <div v-if="summary && summary.topBooks.length" ref="topBooksRef" class="chart chart-square" />
        <el-empty v-else description="No loans in this range" :image-size="80" />
      </el-card>
    </div>

    <p class="muted footnote">
      Press <strong>Refresh</strong> after the nightly overdue scan to update fines and flags.
    </p>
  </div>
</template>

<style scoped>
.range-controls {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.stat {
  padding: 2px;
}

.stat-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.stat-label {
  font-size: 11px;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: var(--app-muted);
}

.stat-value {
  font-size: 30px;
  font-weight: 650;
  letter-spacing: -0.6px;
  line-height: 1.1;
}

.stat-hint {
  font-size: 12px;
  color: var(--app-muted);
}

.danger .stat-value {
  color: #c45656;
}

.chart-card {
  padding: 2px;
}

.chart-head {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.chart-head strong {
  font-size: 15px;
  font-weight: 600;
}

.chart-head .muted {
  font-size: 12px;
}

.chart {
  width: 100%;
}

.chart-trend {
  height: 280px;
}

.chart-square {
  height: 300px;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}

.footnote {
  font-size: 12px;
}

@media (max-width: 960px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .chart-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
