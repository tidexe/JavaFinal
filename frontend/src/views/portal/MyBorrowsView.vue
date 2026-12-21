<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import { getMyBorrows, renewBorrow } from '@/api/borrow'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'

const userStore = useUserStore()
const { t } = useI18n()

const loading = ref(false)
const loadError = ref(false)
const records = ref([])
const total = ref(0)

const filters = reactive({
  status: '',
  page: 1,
  size: 10,
})

const statusOptions = computed(() => [
  { label: t('portal.borrows.statusAll'), value: '' },
  { label: t('common.status.BORROWED'), value: 'BORROWED' },
  { label: t('common.status.OVERDUE'), value: 'OVERDUE' },
  { label: t('common.status.RETURNED'), value: 'RETURNED' },
])

const reader = computed(() => userStore.reader)

async function loadRecords() {
  loading.value = true
  loadError.value = false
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
    loadError.value = true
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
      t('portal.borrows.renewConfirm', { title: row.bookTitle }),
      t('portal.borrows.renewTitle'),
      {
        type: 'info',
        confirmButtonText: t('portal.borrows.renewButton'),
        cancelButtonText: t('common.actions.cancel'),
      }
    )
  } catch {
    return
  }
  try {
    const updated = await renewBorrow(row.id)
    ElMessage.success(
      t('portal.borrows.renewSuccess', { date: formatDateTime(updated.dueDate) })
    )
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
        <h1>{{ t('portal.borrows.title') }}</h1>
        <p v-if="reader">
          {{
            t('portal.borrows.summary', {
              count: reader.borrowingCount,
              max: reader.maxBorrow,
              cardNo: reader.cardNo,
            })
          }}
        </p>
        <p v-else>{{ t('portal.borrows.defaultHint') }}</p>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="status-row">
        <el-radio-group v-model="filters.status" @change="applyStatus">
          <el-radio-button v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </el-radio-button>
        </el-radio-group>
        <span class="muted">{{ t('portal.borrows.returnHint') }}</span>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <BorrowRecordsTable
        :records="records"
        :loading="loading"
        :error="loadError"
        :show-reader="false"
        can-renew
        :max-renew="2"
        @renew="handleRenew"
        @retry="loadRecords"
      />
      <div class="table-footer">
        <span class="summary">
          {{ t('common.counts.records', { count: total }, total) }}
        </span>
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
