<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import { getOverdueBorrows, returnBorrow } from '@/api/borrow'
import { formatMoney } from '@/utils/format'

const loading = ref(false)
const records = ref([])
const total = ref(0)

const pager = reactive({ page: 1, size: 10 })

async function loadOverdue() {
  loading.value = true
  try {
    const result = await getOverdueBorrows({ page: pager.page, size: pager.size })
    records.value = result.content
    total.value = result.totalElements
  } catch {
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function handleReturn(row) {
  let remark
  try {
    const result = await ElMessageBox.prompt(
      `Return “${row.bookTitle}” for ${row.readerName}. Add an optional condition note.`,
      'Return book',
      {
        confirmButtonText: 'Return',
        cancelButtonText: 'Cancel',
        inputPlaceholder: 'Returned in good condition',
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
        `Returned “${row.bookTitle}”. Overdue fine: ¥${formatMoney(updated.fineAmount)}`
      )
    } else {
      ElMessage.success(`Returned “${row.bookTitle}”`)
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
        <h1>Overdue loans</h1>
        <p>Loans that are flagged overdue or already past their due date.</p>
      </div>
      <el-button @click="loadOverdue">Refresh</el-button>
    </header>

    <el-card shadow="never" class="section-card">
      <BorrowRecordsTable
        :records="records"
        :loading="loading"
        can-return
        @return="handleReturn"
      />
      <div class="table-footer">
        <span class="summary">{{ total }} overdue loan{{ total === 1 ? '' : 's' }}</span>
        <el-pagination
          v-model:current-page="pager.page"
          v-model:page-size="pager.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadOverdue"
          @size-change="loadOverdue"
        />
      </div>
    </el-card>
  </div>
</template>
