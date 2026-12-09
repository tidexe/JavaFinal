<script setup>
import { formatDateTime, formatMoney, borrowStatusType } from '@/utils/format'

defineProps({
  records: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  showReader: { type: Boolean, default: true },
  canReturn: { type: Boolean, default: false },
  canRenew: { type: Boolean, default: false },
  maxRenew: { type: Number, default: 2 },
})

const emit = defineEmits(['return', 'renew'])

function canRenewRecord(record, maxRenew) {
  return record.status === 'BORROWED' && record.renewCount < maxRenew
}
</script>

<template>
  <el-table v-loading="loading" :data="records" class="records-table">
    <el-table-column label="Book" min-width="220">
      <template #default="{ row }">
        <div class="book-cell">
          <span class="book-title">{{ row.bookTitle || '—' }}</span>
          <span class="book-isbn">{{ row.bookIsbn }}</span>
        </div>
      </template>
    </el-table-column>

    <el-table-column v-if="showReader" label="Reader" min-width="150">
      <template #default="{ row }">
        <div class="book-cell">
          <span class="book-title">{{ row.readerName || '—' }}</span>
          <span class="book-isbn">{{ row.readerCardNo }}</span>
        </div>
      </template>
    </el-table-column>

    <el-table-column label="Borrowed" width="150">
      <template #default="{ row }">{{ formatDateTime(row.borrowDate) }}</template>
    </el-table-column>

    <el-table-column label="Due" width="150">
      <template #default="{ row }">
        <div>{{ formatDateTime(row.dueDate) }}</div>
        <div v-if="row.overdueDays > 0" class="overdue-note">
          {{ row.overdueDays }} day{{ row.overdueDays === 1 ? '' : 's' }} overdue
        </div>
      </template>
    </el-table-column>

    <el-table-column label="Status" width="110">
      <template #default="{ row }">
        <el-tag :type="borrowStatusType(row.status)" size="small">{{ row.status }}</el-tag>
      </template>
    </el-table-column>

    <el-table-column label="Renewals" width="92" align="center">
      <template #default="{ row }">{{ row.renewCount }}</template>
    </el-table-column>

    <el-table-column label="Fine" width="92" align="right">
      <template #default="{ row }">
        <span :class="{ 'fine-due': Number(row.fineAmount) > 0 }">
          ¥{{ formatMoney(row.fineAmount) }}
        </span>
      </template>
    </el-table-column>

    <el-table-column v-if="canReturn || canRenew" label="Actions" width="140" fixed="right">
      <template #default="{ row }">
        <el-button
          v-if="canReturn && row.status !== 'RETURNED'"
          link
          type="primary"
          size="small"
          @click="emit('return', row)"
        >
          Return
        </el-button>
        <el-button
          v-if="canRenew && canRenewRecord(row, maxRenew)"
          link
          type="success"
          size="small"
          @click="emit('renew', row)"
        >
          Renew
        </el-button>
      </template>
    </el-table-column>

    <template #empty>
      <el-empty description="No loan records yet" :image-size="80" />
    </template>
  </el-table>
</template>

<style scoped>
.book-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.book-title {
  font-weight: 600;
}

.book-isbn {
  color: var(--app-muted);
  font-size: 11.5px;
  margin-top: 2px;
}

.overdue-note {
  color: #c45656;
  font-size: 11.5px;
  margin-top: 2px;
}

.fine-due {
  color: #c45656;
  font-weight: 600;
}
</style>
