<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import { getOverdueBorrows, returnBorrow } from '@/api/borrow'
import { formatMoney } from '@/utils/format'

const { t } = useI18n()
const loading = ref(false)
const loadError = ref(false)
const records = ref([])
const total = ref(0)

const pager = reactive({ page: 1, size: 10 })

async function loadOverdue() {
  loading.value = true
  loadError.value = false
  try {
    const result = await getOverdueBorrows({ page: pager.page, size: pager.size })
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

function applyPageSize() {
  pager.page = 1
  loadOverdue()
}

async function handleReturn(row) {
  let remark
  try {
    const result = await ElMessageBox.prompt(
      t('circulation.returnDialog.prompt', { title: row.bookTitle, name: row.readerName }),
      t('circulation.returnDialog.title'),
      {
        confirmButtonText: t('circulation.returnDialog.confirm'),
        cancelButtonText: t('common.actions.cancel'),
        inputPlaceholder: t('circulation.returnDialog.inputPlaceholder'),
      }
    )
    remark = result.value || ''
  } catch {
    return
  }

  try {
    const updated = await returnBorrow(row.id, { remark: remark || null })
    if (Number(updated.fineAmount) > 0) {
      ElMessage.warning(
        t('circulation.returnDialog.successWithFine', {
          title: row.bookTitle,
          amount: formatMoney(updated.fineAmount),
        })
      )
    } else {
      ElMessage.success(t('circulation.returnDialog.success', { title: row.bookTitle }))
    }
    loadOverdue()
  } catch {
    // Error toast already shown.
  }
}

onMounted(loadOverdue)
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>{{ t('overdue.title') }}</h1>
        <p>{{ t('overdue.subtitle') }}</p>
      </div>
      <el-button @click="loadOverdue">{{ t('common.actions.refresh') }}</el-button>
    </header>

    <el-card shadow="never" class="section-card">
      <BorrowRecordsTable
        :records="records"
        :loading="loading"
        :error="loadError"
        can-return
        @return="handleReturn"
        @retry="loadOverdue"
      />
      <div class="table-footer">
        <span class="summary">
          {{ t('common.counts.overdueLoans', { count: total }, total) }}
        </span>
        <el-pagination
          v-model:current-page="pager.page"
          v-model:page-size="pager.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadOverdue"
          @size-change="applyPageSize"
        />
      </div>
    </el-card>
  </div>
</template>
