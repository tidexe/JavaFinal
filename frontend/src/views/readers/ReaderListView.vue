<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import ReaderFormDialog from '@/components/reader/ReaderFormDialog.vue'
import { getReader, searchReaders, updateReaderStatus } from '@/api/reader'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const isAdmin = computed(() => userStore.isAdmin)

const loading = ref(false)
const readers = ref([])
const total = ref(0)

const filters = reactive({
  keyword: '',
  status: '',
  page: 1,
  size: 10,
})

const formVisible = ref(false)
const editingReader = ref(null)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function loadReaders() {
  loading.value = true
  try {
    const result = await searchReaders({
      keyword: filters.keyword,
      status: filters.status,
      page: filters.page,
      size: filters.size,
    })
    readers.value = result.content
    total.value = result.totalElements
  } catch {
    readers.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  filters.page = 1
  loadReaders()
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  filters.page = 1
  loadReaders()
}

function openEdit(row) {
  editingReader.value = row
  formVisible.value = true
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getReader(row.id)
  } catch {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function toggleStatus(row) {
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? 'enable' : 'disable'
  try {
    await ElMessageBox.confirm(
      `Do you want to ${action} the account of ${row.name} (${row.cardNo})?`,
      `${action === 'enable' ? 'Enable' : 'Disable'} reader`,
      { type: 'warning', confirmButtonText: action === 'enable' ? 'Enable' : 'Disable' }
    )
  } catch {
    return
  }
  try {
    await updateReaderStatus(row.id, nextStatus)
    ElMessage.success(`Reader ${action}d`)
    loadReaders()
  } catch {
    // Error toast already shown.
  }
}

onMounted(loadReaders)
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>Readers</h1>
        <p>Directory of library members, quotas and account status.</p>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="Name, card number, phone or email"
          clearable
          @keyup.enter="applyFilters"
          @clear="applyFilters"
        />
        <el-select v-model="filters.status" placeholder="Status" clearable>
          <el-option label="Active" :value="1" />
          <el-option label="Disabled" :value="0" />
        </el-select>
        <el-button type="primary" plain @click="applyFilters">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <el-table v-loading="loading" :data="readers" row-key="id">
        <el-table-column label="Reader" min-width="190">
          <template #default="{ row }">
            <div class="reader-cell">
              <strong>{{ row.name }}</strong>
              <span class="muted">{{ row.cardNo }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="Contact" min-width="200">
          <template #default="{ row }">
            <div class="reader-cell">
              <span>{{ row.email || '—' }}</span>
              <span class="muted">{{ row.phone || '—' }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="Loans" width="120" align="center">
          <template #default="{ row }">
            <span :class="{ 'quota-full': row.borrowingCount >= row.maxBorrow }">
              {{ row.borrowingCount }} / {{ row.maxBorrow }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="Status" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? 'Active' : 'Disabled' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="Actions" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">View</el-button>
            <el-button link type="primary" size="small" @click="openEdit(row)">Edit</el-button>
            <el-button
              v-if="isAdmin"
              link
              :type="row.status === 1 ? 'danger' : 'success'"
              size="small"
              @click="toggleStatus(row)"
            >
              {{ row.status === 1 ? 'Disable' : 'Enable' }}
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="No readers match your filters" :image-size="90" />
        </template>
      </el-table>

      <div class="table-footer">
        <span class="summary">{{ total }} reader{{ total === 1 ? '' : 's' }}</span>
        <el-pagination
          v-model:current-page="filters.page"
          v-model:page-size="filters.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadReaders"
          @size-change="applyFilters"
        />
      </div>
    </el-card>

    <ReaderFormDialog
      v-model="formVisible"
      :reader="editingReader"
      @saved="loadReaders"
    />

    <el-drawer v-model="detailVisible" title="Reader profile" size="620px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="drawer-head">
            <div>
              <h2>{{ detail.name }}</h2>
              <p class="muted">{{ detail.cardNo }}</p>
            </div>
            <el-tag :type="detail.status === 1 ? 'success' : 'info'">
              {{ detail.status === 1 ? 'Active' : 'Disabled' }}
            </el-tag>
          </div>

          <el-descriptions :column="2" border class="drawer-desc">
            <el-descriptions-item label="Email">{{ detail.email || '—' }}</el-descriptions-item>
            <el-descriptions-item label="Phone">{{ detail.phone || '—' }}</el-descriptions-item>
            <el-descriptions-item label="Borrow quota">{{ detail.maxBorrow }}</el-descriptions-item>
            <el-descriptions-item label="Active loans">{{ detail.borrowingCount }}</el-descriptions-item>
          </el-descriptions>

          <h3 class="drawer-section">Loans currently held</h3>
          <BorrowRecordsTable :records="detail.activeBorrows" :show-reader="false" />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.reader-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
}

.quota-full {
  color: #c45656;
  font-weight: 600;
}

.drawer-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 18px;
}

.drawer-head h2 {
  font-size: 20px;
  font-weight: 650;
}

.drawer-desc {
  margin-bottom: 26px;
}

.drawer-section {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
}
</style>
