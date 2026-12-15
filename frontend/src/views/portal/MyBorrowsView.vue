<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import { getMyBorrows, renewBorrow } from '@/api/borrow'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'

const userStore = useUserStore()

const loading = ref(false)
const records = ref([])
const total = ref(0)

const filters = reactive({
  status: '',
  page: 1,
  size: 10,
})

const statusOptions = [
  { label: 'All', value: '' },
  { label: 'Borrowed', value: 'BORROWED' },
  { label: 'Overdue', value: 'OVERDUE' },
  { label: 'Returned', value: 'RETURNED' },
]

const reader = computed(() => userStore.reader)

async function loadRecords() {
  loading.value = true
  try {
    const result = await getMyBorrows({
      status: filters.status,
      page: filters.page,
      size: filters.size,
      sort: 'borrowDate,desc',
    })
    records.value = result.content
    total.value = result.totalElements
  } catch {
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function applyStatus() {
  filters.page = 1
  loadRecords()
}

async function handleRenew(row) {
  try {
    await ElMessageBox.confirm(
      `Extend “${row.bookTitle}” by one loan period? You can renew twice per loan.`,
      'Renew loan',
      { type: 'info', confirmButtonText: 'Renew', cancelButtonText: 'Cancel' }
    )
  } catch {
    return
  }
  try {
    const updated = await renewBorrow(row.id)
    ElMessage.success(`Renewed — new due date ${formatDateTime(updated.dueDate)}`)
    await userStore.fetchMe()
    loadRecords()
  } catch {
    // Error toast already shown.
  }
}

onMounted(async () => {
  loadRecords()
  try {
    await userStore.fetchMe()
  } catch {
    // Session errors are handled globally.
  }
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>My borrows</h1>
        <p v-if="reader">
          {{ reader.borrowingCount }} of {{ reader.maxBorrow }} loan slots in use · Card
          {{ reader.cardNo }}
        </p>
        <p v-else>Loans checked out under your reader card.</p>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="status-row">
        <el-radio-group v-model="filters.status" @change="applyStatus">
          <el-radio-button v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </el-radio-button>
        </el-radio-group>
        <span class="muted">Have a book to return? Bring it to the circulation desk.</span>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <BorrowRecordsTable
        :records="records"
        :loading="loading"
        :show-reader="false"
        can-renew
        :max-renew="2"
        @renew="handleRenew"
      />
      <div class="table-footer">
        <span class="summary">{{ total }} record{{ total === 1 ? '' : 's' }}</span>
        <el-pagination
          v-model:current-page="filters.page"
          v-model:page-size="filters.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadRecords"
          @size-change="applyStatus"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.status-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.status-row .muted {
  font-size: 12px;
}
</style>
