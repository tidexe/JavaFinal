<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

import LoadError from '@/components/common/LoadError.vue'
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

const { t, locale } = useI18n()
const loading = ref(false)
const loadError = ref(false)
const summary = ref(null)
const range = ref([daysAgoString(29), todayString()])

const trendRef = ref(null)
const categoryRef = ref(null)
const topBooksRef = ref(null)

let trendChart = null
let categoryChart = null
let topBooksChart = null

const shortcuts = computed(() => [
  { text: t('dashboard.shortcuts.last7'), value: () => dateRange(6) },
  { text: t('dashboard.shortcuts.last30'), value: () => dateRange(29) },
  { text: t('dashboard.shortcuts.last90'), value: () => dateRange(89) },
])

function dateRange(days) {
  const end = new Date()
  const start = new Date()
  start.setDate(start.getDate() - days)
  return [start, end]
}

async function loadSummary() {
  loading.value = true
  loadError.value = false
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
    loadError.value = true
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
      legend: {
        data: [t('dashboard.charts.borrowed'), t('dashboard.charts.returned')],
        right: 0,
        top: 0,
        itemWidth: 12,
        itemHeight: 8,
      },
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
          name: t('dashboard.charts.borrowed'),
          type: 'line',
          smooth: true,
          symbol: 'none',
          areaStyle: { opacity: 0.12 },
          data: points.map((point) => point.borrowCount),
        },
        {
          name: t('dashboard.charts.returned'),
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
      tooltip: { trigger: 'item', formatter: t('dashboard.charts.categoryTooltip') },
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
          name: t('dashboard.charts.titlesSeries'),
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
          name: t('dashboard.charts.loansSeries'),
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

watch(locale, () => {
  if (summary.value) renderCharts()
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
        <h1>{{ t('dashboard.title') }}</h1>
        <p>{{ t('dashboard.subtitle') }}</p>
      </div>
      <div class="range-controls">
        <el-date-picker
          v-model="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          :start-placeholder="t('dashboard.from')"
          :end-placeholder="t('dashboard.to')"
          :shortcuts="shortcuts"
          unlink-panels
          @change="loadSummary"
        />
        <el-button :loading="loading" @click="loadSummary">{{ t('dashboard.refresh') }}</el-button>
      </div>
    </header>

    <LoadError v-if="loadError" class="section-card" @retry="loadSummary" />

    <div v-else-if="summary" class="stat-grid">
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.titles') }}</span>
          <strong class="stat-value">{{ summary.totalBooks }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.titlesHint') }}</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.copiesOnShelf') }}</span>
          <strong class="stat-value">{{ summary.totalAvailable }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.copiesOnShelfHint') }}</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.readers') }}</span>
          <strong class="stat-value">{{ summary.totalReaders }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.readersHint') }}</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.activeLoans') }}</span>
          <strong class="stat-value">{{ summary.activeBorrows }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.activeLoansHint') }}</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat danger">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.overdue') }}</span>
          <strong class="stat-value">{{ summary.overdueBorrows }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.overdueHint') }}</span>
        </div>
      </el-card>
      <el-card shadow="never" class="section-card stat">
        <div class="stat-body">
          <span class="stat-label">{{ t('dashboard.stats.unpaidFines') }}</span>
          <strong class="stat-value">¥{{ formatMoney(summary.unpaidFineTotal) }}</strong>
          <span class="stat-hint">{{ t('dashboard.stats.unpaidFinesHint') }}</span>
        </div>
      </el-card>
    </div>

    <el-skeleton v-else :rows="3" animated />

    <template v-if="!loadError">
      <el-card shadow="never" class="section-card chart-card">
      <template #header>
        <div class="chart-head">
          <strong>{{ t('dashboard.charts.borrowVsReturn') }}</strong>
          <span class="muted">{{ t('dashboard.charts.borrowVsReturnHint') }}</span>
        </div>
      </template>
      <div ref="trendRef" class="chart chart-trend" />
    </el-card>

    <div class="chart-grid">
      <el-card shadow="never" class="section-card chart-card">
        <template #header>
          <div class="chart-head">
            <strong>{{ t('dashboard.charts.catalogueByCategory') }}</strong>
            <span class="muted">{{ t('dashboard.charts.catalogueByCategoryHint') }}</span>
          </div>
        </template>
        <div
          v-if="summary && summary.categoryDistribution.length"
          ref="categoryRef"
          class="chart chart-square"
        />
        <el-empty
          v-else-if="!loading"
          :description="t('dashboard.emptyCategories')"
          :image-size="80"
        />
      </el-card>

      <el-card shadow="never" class="section-card chart-card">
        <template #header>
          <div class="chart-head">
            <strong>{{ t('dashboard.charts.mostBorrowed') }}</strong>
            <span class="muted">{{ t('dashboard.charts.mostBorrowedHint') }}</span>
          </div>
        </template>
        <div v-if="summary && summary.topBooks.length" ref="topBooksRef" class="chart chart-square" />
        <el-empty v-else-if="!loading" :description="t('dashboard.emptyLoans')" :image-size="80" />
      </el-card>
    </div>
    </template>

    <p class="muted footnote">
      {{ t('dashboard.footnoteBefore') }}<strong>{{ t('dashboard.refresh') }}</strong>{{ t('dashboard.footnoteAfter') }}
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
