<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'

import LoadError from '@/components/common/LoadError.vue'
import { getFines } from '@/api/fine'
import { fineStatusType, formatDateTime, formatMoney } from '@/utils/format'

const { t } = useI18n()
const loading = ref(false)
const loadError = ref(false)
const fines = ref([])
const total = ref(0)

const filters = reactive({
  status: '',
  readerId: '',
  page: 1,
  size: 10,
})

async function loadFines() {
  loading.value = true
  loadError.value = false
  try {
    const result = await getFines({
      status: filters.status,
      readerId: filters.readerId === '' ? null : Number(filters.readerId),
      page: filters.page,
      size: filters.size,
    })
    fines.value = result.content
    total.value = result.totalElements
  } catch {
    fines.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  filters.page = 1
  loadFines()
}

onMounted(loadFines)
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>{{ t('fines.title') }}</h1>
        <p>{{ t('fines.subtitle') }}</p>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="filter-bar">
        <el-select v-model="filters.status" :placeholder="t('fines.statusPlaceholder')" clearable>
          <el-option :label="t('common.status.UNPAID')" value="UNPAID" />
          <el-option :label="t('common.status.PAID')" value="PAID" />
          <el-option :label="t('common.status.WAIVED')" value="WAIVED" />
        </el-select>
        <el-input
          v-model="filters.readerId"
          :placeholder="t('fines.readerIdPlaceholder')"
          clearable
          @keyup.enter="applyFilters"
          @clear="applyFilters"
        />
        <el-button type="primary" plain @click="applyFilters">
          {{ t('common.actions.search') }}
        </el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <el-table v-loading="loading" :data="fines" row-key="id">
        <el-table-column prop="id" :label="t('fines.columns.fine')" width="90" />
        <el-table-column prop="borrowId" :label="t('fines.columns.loan')" width="100" />
        <el-table-column :label="t('fines.columns.amount')" width="130" align="right">
          <template #default="{ row }">¥{{ formatMoney(row.amount) }}</template>
        </el-table-column>
        <el-table-column :label="t('fines.columns.status')" width="120">
          <template #default="{ row }">
            <el-tag :type="fineStatusType(row.status)" size="small">
              {{ t(`common.status.${row.status}`) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('fines.columns.raised')" min-width="160">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('fines.columns.paidAt')" min-width="160">
          <template #default="{ row }">{{ formatDateTime(row.paidAt) }}</template>
        </el-table-column>
        <template #empty>
          <LoadError v-if="loadError" @retry="loadFines" />
          <el-empty v-else :description="t('fines.empty')" :image-size="90" />
        </template>
      </el-table>

      <div class="table-footer">
        <span class="summary">
          {{ t('common.counts.fines', { count: total }, total) }}
        </span>
        <el-pagination
          v-model:current-page="filters.page"
          v-model:page-size="filters.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadFines"
          @size-change="applyFilters"
        />
      </div>
    </el-card>
  </div>
</template>
