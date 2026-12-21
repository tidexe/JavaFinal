<script setup>
import { useI18n } from 'vue-i18n'

import LoadError from '@/components/common/LoadError.vue'
import { formatDateTime, formatMoney, borrowStatusType } from '@/utils/format'

defineProps({
  records: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: Boolean, default: false },
  showReader: { type: Boolean, default: true },
  canReturn: { type: Boolean, default: false },
  canRenew: { type: Boolean, default: false },
  maxRenew: { type: Number, default: 2 },
})

const emit = defineEmits(['return', 'renew', 'retry'])
const { t } = useI18n()

function canRenewRecord(record, maxRenew) {
  return record.status === 'BORROWED' && record.renewCount < maxRenew
}
</script>

<template>
  <el-table v-loading="loading" :data="records" class="records-table">
    <el-table-column :label="t('borrowTable.columns.book')" min-width="220">
      <template #default="{ row }">
        <div class="book-cell">
          <span class="book-title">{{ row.bookTitle || '—' }}</span>
          <span class="book-isbn">{{ row.bookIsbn }}</span>
        </div>
      </template>
    </el-table-column>

    <el-table-column v-if="showReader" :label="t('borrowTable.columns.reader')" min-width="150">
      <template #default="{ row }">
        <div class="book-cell">
          <span class="book-title">{{ row.readerName || '—' }}</span>
          <span class="book-isbn">{{ row.readerCardNo }}</span>
        </div>
      </template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.borrowed')" width="150">
      <template #default="{ row }">{{ formatDateTime(row.borrowDate) }}</template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.due')" width="150">
      <template #default="{ row }">
        <div>{{ formatDateTime(row.dueDate) }}</div>
        <div v-if="row.overdueDays > 0" class="overdue-note">
          {{ t('common.counts.overdueDays', { count: row.overdueDays }, row.overdueDays) }}
        </div>
      </template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.returned')" width="150">
      <template #default="{ row }">{{ formatDateTime(row.returnDate) }}</template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.status')" width="110">
      <template #default="{ row }">
        <el-tag :type="borrowStatusType(row.status)" size="small">
          {{ t(`common.status.${row.status}`) }}
        </el-tag>
      </template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.renewals')" width="92" align="center">
      <template #default="{ row }">{{ row.renewCount }}</template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.fine')" width="92" align="right">
      <template #default="{ row }">
        <span :class="{ 'fine-due': Number(row.fineAmount) > 0 }">
          ¥{{ formatMoney(row.fineAmount) }}
        </span>
      </template>
    </el-table-column>

    <el-table-column :label="t('borrowTable.columns.remark')" min-width="150">
      <template #default="{ row }">{{ row.remark || '—' }}</template>
    </el-table-column>

    <el-table-column
      v-if="canReturn || canRenew"
      :label="t('borrowTable.columns.actions')"
      width="140"
      fixed="right"
    >
      <template #default="{ row }">
        <el-button
          v-if="canReturn && row.status !== 'RETURNED'"
          link
          type="primary"
          size="small"
          @click="emit('return', row)"
        >
          {{ t('borrowTable.return') }}
        </el-button>
        <el-button
          v-if="canRenew && canRenewRecord(row, maxRenew)"
          link
          type="success"
          size="small"
          @click="emit('renew', row)"
        >
          {{ t('borrowTable.renew') }}
        </el-button>
      </template>
    </el-table-column>

    <template #empty>
      <LoadError v-if="error" @retry="emit('retry')" />
      <el-empty v-else :description="t('borrowTable.empty')" :image-size="80" />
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
