<script setup>
import { onMounted, reactive, ref } from 'vue'

import { getMyFines } from '@/api/fine'
import { fineStatusType, formatDateTime, formatMoney } from '@/utils/format'

const loading = ref(false)
const fines = ref([])
const total = ref(0)

const filters = reactive({
  status: '',
  page: 1,
  size: 10,
})

async function loadFines() {
  loading.value = true
  try {
    const result = await getMyFines({
      status: filters.status,
      page: filters.page,
      size: filters.size,
      sort: 'createdAt,desc',
    })
    fines.value = result.content
    total.value = result.totalElements
  } catch {
    fines.value = []
    total.value = 0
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
        <h1>My fines</h1>
        <p>Overdue charges on your loans. Fines are settled at the circulation desk.</p>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="filter-bar">
        <el-select v-model="filters.status" placeholder="Status" clearable>
          <el-option label="Unpaid" value="UNPAID" />
          <el-option label="Paid" value="PAID" />
          <el-option label="Waived" value="WAIVED" />
        </el-select>
        <el-button type="primary" plain @click="applyFilters">Search</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <el-table v-loading="loading" :data="fines" row-key="id">
        <el-table-column prop="id" label="Fine" width="90" />
        <el-table-column prop="borrowId" label="Loan" width="100" />
        <el-table-column label="Amount" width="140" align="right">
          <template #default="{ row }">
            <span :class="{ 'fine-due': row.status === 'UNPAID' }">¥{{ formatMoney(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="Status" width="120">
          <template #default="{ row }">
            <el-tag :type="fineStatusType(row.status)" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Raised" min-width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="Paid at" min-width="170">
          <template #default="{ row }">{{ formatDateTime(row.paidAt) }}</template>
        </el-table-column>
        <template #empty>
          <el-empty description="No fines — keep returning on time" :image-size="90" />
        </template>
      </el-table>

      <div class="table-footer">
        <span class="summary">{{ total }} fine{{ total === 1 ? '' : 's' }}</span>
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

<style scoped>
.fine-due {
  color: #c45656;
  font-weight: 600;
}
</style>
