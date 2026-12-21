<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import BorrowRecordsTable from '@/components/borrow/BorrowRecordsTable.vue'
import { getBorrows, createBorrow, renewBorrow, returnBorrow } from '@/api/borrow'
import { getBook, searchBooks } from '@/api/book'
import { getReader, searchReaders } from '@/api/reader'
import { formatDateTime, formatMoney } from '@/utils/format'

const route = useRoute()
const { t } = useI18n()

const tab = ref('new')

const readerKeyword = ref('')
const readerLoading = ref(false)
const readerError = ref(false)
const readerResults = ref([])
const readerSearched = ref(false)
const selectedReader = ref(null)

const bookKeyword = ref('')
const bookLoading = ref(false)
const bookError = ref(false)
const bookResults = ref([])
const bookSearched = ref(false)
const selectedBook = ref(null)
const loanDays = ref(30)
const submitting = ref(false)

const recordsLoading = ref(false)
const recordsError = ref(false)
const records = ref([])
const recordsTotal = ref(0)
const recordFilters = reactive({
  keyword: '',
  status: '',
  readerId: '',
  bookId: '',
  borrowDateFrom: '',
  borrowDateTo: '',
  sort: 'borrowDate,desc',
  page: 1,
  size: 10,
})

const recordSortOptions = computed(() => [
  { label: t('circulation.records.sortBorrowDateDesc'), value: 'borrowDate,desc' },
  { label: t('circulation.records.sortDueDateAsc'), value: 'dueDate,asc' },
  { label: t('circulation.records.sortDueDateDesc'), value: 'dueDate,desc' },
])

const canCreate = computed(() => {
  const reader = selectedReader.value
  const book = selectedBook.value
  if (!reader || !book) return false
  return (
    reader.status === 1 &&
    book.status === 1 &&
    book.availableStock > 0 &&
    reader.borrowingCount < reader.maxBorrow
  )
})

const quotaText = computed(() => {
  if (!selectedReader.value) return ''
  const reader = selectedReader.value
  return t('circulation.reader.quotaText', {
    used: reader.borrowingCount,
    max: reader.maxBorrow,
  })
})

async function searchReader() {
  if (!readerKeyword.value.trim()) return
  readerLoading.value = true
  readerSearched.value = true
  readerError.value = false
  try {
    const result = await searchReaders({ keyword: readerKeyword.value, size: 6 })
    readerResults.value = result.content
  } catch {
    readerResults.value = []
    readerError.value = true
  } finally {
    readerLoading.value = false
  }
}

async function selectReader(row) {
  try {
    selectedReader.value = await getReader(row.id)
    readerResults.value = []
    readerSearched.value = false
    readerKeyword.value = ''
  } catch {
    // Error toast already shown.
  }
}

function clearReader() {
  selectedReader.value = null
  readerKeyword.value = ''
  readerResults.value = []
  readerSearched.value = false
  readerError.value = false
}

async function searchBook() {
  if (!bookKeyword.value.trim()) return
  bookLoading.value = true
  bookSearched.value = true
  bookError.value = false
  try {
    const result = await searchBooks({
      keyword: bookKeyword.value,
      available: true,
      status: 1,
      size: 6,
    })
    bookResults.value = result.content
  } catch {
    bookResults.value = []
    bookError.value = true
  } finally {
    bookLoading.value = false
  }
}

function selectBook(row) {
  selectedBook.value = row
  bookResults.value = []
  bookSearched.value = false
  bookKeyword.value = ''
}

function clearBook() {
  selectedBook.value = null
  bookKeyword.value = ''
  bookResults.value = []
  bookSearched.value = false
  bookError.value = false
}

async function submitLoan() {
  if (!canCreate.value) return
  submitting.value = true
  try {
    const record = await createBorrow({
      readerId: selectedReader.value.id,
      bookId: selectedBook.value.id,
      loanDays: Number(loanDays.value),
    })
    ElMessage.success(
      t('circulation.loan.created', { date: formatDateTime(record.dueDate) })
    )
    selectedBook.value = null
    if (selectedReader.value) {
      selectedReader.value = await getReader(selectedReader.value.id)
    }
    loadRecords()
  } catch {
    // Business rule errors are surfaced by the interceptor.
  } finally {
    submitting.value = false
  }
}

async function refreshAfterAction() {
  if (selectedReader.value) {
    selectedReader.value = await getReader(selectedReader.value.id)
  }
  loadRecords()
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
    await refreshAfterAction()
  } catch {
    // Error toast already shown.
  }
}

async function handleRenew(row) {
  try {
    await ElMessageBox.confirm(
      t('circulation.renewDialog.prompt', { title: row.bookTitle }),
      t('circulation.renewDialog.title'),
      {
        type: 'info',
        confirmButtonText: t('circulation.renewDialog.confirm'),
        cancelButtonText: t('common.actions.cancel'),
      }
    )
  } catch {
    return
  }
  try {
    const updated = await renewBorrow(row.id)
    ElMessage.success(
      t('circulation.renewDialog.success', { date: formatDateTime(updated.dueDate) })
    )
    await refreshAfterAction()
  } catch {
    // Error toast already shown.
  }
}

async function loadRecords() {
  recordsLoading.value = true
  recordsError.value = false
  try {
    const result = await getBorrows({
      keyword: recordFilters.keyword,
      status: recordFilters.status,
      readerId: recordFilters.readerId === '' ? null : Number(recordFilters.readerId),
      bookId: recordFilters.bookId === '' ? null : Number(recordFilters.bookId),
      borrowDateFrom: recordFilters.borrowDateFrom || null,
      borrowDateTo: recordFilters.borrowDateTo || null,
      sort: recordFilters.sort,
      page: recordFilters.page,
      size: recordFilters.size,
    })
    records.value = result.content
    recordsTotal.value = result.totalElements
  } catch {
    records.value = []
    recordsTotal.value = 0
    recordsError.value = true
  } finally {
    recordsLoading.value = false
  }
}

function applyRecordFilters() {
  recordFilters.page = 1
  loadRecords()
}

function resetRecordFilters() {
  recordFilters.keyword = ''
  recordFilters.status = ''
  recordFilters.readerId = ''
  recordFilters.bookId = ''
  recordFilters.borrowDateFrom = ''
  recordFilters.borrowDateTo = ''
  recordFilters.sort = 'borrowDate,desc'
  recordFilters.page = 1
  loadRecords()
}

async function loadInitialBook() {
  const bookId = route.query.bookId
  if (!bookId) return
  try {
    const book = await getBook(bookId)
    selectedBook.value = book
  } catch {
    // The book may have been removed; ignore.
  }
}

onMounted(() => {
  loadRecords()
  loadInitialBook()
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>{{ t('circulation.title') }}</h1>
        <p>{{ t('circulation.subtitle') }}</p>
      </div>
    </header>

    <el-tabs v-model="tab" class="desk-tabs">
      <el-tab-pane :label="t('circulation.tabs.newLoan')" name="new">
        <div class="desk-grid">
          <el-card shadow="never" class="section-card desk-card">
            <template #header>
              <div class="card-heading">
                <span class="step">1</span>
                <div>
                  <strong>{{ t('circulation.reader.title') }}</strong>
                  <p class="muted">{{ t('circulation.reader.hint') }}</p>
                </div>
              </div>
            </template>

            <div v-if="!selectedReader" class="picker">
              <div class="picker-search">
                <el-input
                  v-model="readerKeyword"
                  :placeholder="t('circulation.reader.placeholder')"
                  clearable
                  @keyup.enter="searchReader"
                />
                <el-button type="primary" :loading="readerLoading" @click="searchReader">
                  {{ t('common.actions.find') }}
                </el-button>
              </div>

              <div v-if="readerError" class="picker-empty">
                {{ t('errors.loadFailedTitle') }}
                <el-button link type="primary" @click="searchReader">
                  {{ t('common.actions.retry') }}
                </el-button>
              </div>
              <div
                v-else-if="readerSearched && !readerResults.length && !readerLoading"
                class="picker-empty"
              >
                {{ t('circulation.reader.noMatches') }}
              </div>

              <ul v-if="readerResults.length" class="result-list">
                <li v-for="reader in readerResults" :key="reader.id">
                  <div class="result-main">
                    <strong>{{ reader.name }}</strong>
                    <span class="muted">{{ reader.cardNo }}</span>
                    <span class="muted">
                      {{ t('circulation.reader.loans', { count: reader.borrowingCount, max: reader.maxBorrow }) }}
                    </span>
                  </div>
                  <el-tag :type="reader.status === 1 ? 'success' : 'info'" size="small">
                    {{ reader.status === 1 ? t('common.readerStatus.active') : t('common.readerStatus.disabled') }}
                  </el-tag>
                  <el-button size="small" type="primary" plain @click="selectReader(reader)">
                    {{ t('common.actions.select') }}
                  </el-button>
                </li>
              </ul>
            </div>

            <div v-else class="selected-entity">
              <div class="entity-head">
                <div>
                  <h3>{{ selectedReader.name }}</h3>
                  <p class="muted">{{ selectedReader.cardNo }}</p>
                </div>
                <el-tag :type="selectedReader.status === 1 ? 'success' : 'info'">
                  {{ selectedReader.status === 1 ? t('common.readerStatus.active') : t('common.readerStatus.disabled') }}
                </el-tag>
              </div>
              <dl class="entity-meta">
                <div><dt>{{ t('circulation.reader.email') }}</dt><dd>{{ selectedReader.email || '—' }}</dd></div>
                <div><dt>{{ t('circulation.reader.phone') }}</dt><dd>{{ selectedReader.phone || '—' }}</dd></div>
                <div><dt>{{ t('circulation.reader.quota') }}</dt><dd>{{ quotaText }}</dd></div>
              </dl>
              <el-alert
                v-if="selectedReader.status !== 1"
                type="warning"
                :closable="false"
                show-icon
                :title="t('circulation.reader.disabledAlert')"
              />
              <el-alert
                v-else-if="selectedReader.borrowingCount >= selectedReader.maxBorrow"
                type="warning"
                :closable="false"
                show-icon
                :title="t('circulation.reader.quotaAlert')"
              />
              <el-button link type="primary" @click="clearReader">
                {{ t('circulation.reader.change') }}
              </el-button>
            </div>
          </el-card>

          <el-card shadow="never" class="section-card desk-card">
            <template #header>
              <div class="card-heading">
                <span class="step">2</span>
                <div>
                  <strong>{{ t('circulation.book.title') }}</strong>
                  <p class="muted">{{ t('circulation.book.hint') }}</p>
                </div>
              </div>
            </template>

            <div v-if="!selectedBook" class="picker">
              <div class="picker-search">
                <el-input
                  v-model="bookKeyword"
                  :placeholder="t('circulation.book.placeholder')"
                  clearable
                  @keyup.enter="searchBook"
                />
                <el-button type="primary" :loading="bookLoading" @click="searchBook">
                  {{ t('common.actions.find') }}
                </el-button>
              </div>

              <div v-if="bookError" class="picker-empty">
                {{ t('errors.loadFailedTitle') }}
                <el-button link type="primary" @click="searchBook">
                  {{ t('common.actions.retry') }}
                </el-button>
              </div>
              <div
                v-else-if="bookSearched && !bookResults.length && !bookLoading"
                class="picker-empty"
              >
                {{ t('circulation.book.noMatches') }}
              </div>

              <ul v-if="bookResults.length" class="result-list">
                <li v-for="book in bookResults" :key="book.id">
                  <div class="result-main">
                    <strong>{{ book.title }}</strong>
                    <span class="muted">{{ book.author }}</span>
                    <span class="muted">{{ book.isbn }}</span>
                  </div>
                  <div class="result-side">
                    <span class="stock">{{ book.availableStock }} / {{ book.totalStock }}</span>
                    <el-button size="small" type="primary" plain @click="selectBook(book)">
                      {{ t('common.actions.select') }}
                    </el-button>
                  </div>
                </li>
              </ul>
            </div>

            <div v-else class="selected-entity">
              <div class="entity-head">
                <div>
                  <h3>{{ selectedBook.title }}</h3>
                  <p class="muted">{{ selectedBook.author }} · {{ selectedBook.isbn }}</p>
                </div>
                <el-tag :type="selectedBook.availableStock > 0 ? 'success' : 'danger'">
                  {{ t('circulation.book.available', { count: selectedBook.availableStock }) }}
                </el-tag>
              </div>
              <dl class="entity-meta">
                <div><dt>{{ t('circulation.book.shelf') }}</dt><dd>{{ selectedBook.location || '—' }}</dd></div>
                <div><dt>{{ t('circulation.book.category') }}</dt><dd>{{ selectedBook.categoryName || '—' }}</dd></div>
                <div>
                  <dt>{{ t('circulation.book.stock') }}</dt>
                  <dd>
                    {{ t('circulation.book.stockValue', { available: selectedBook.availableStock, total: selectedBook.totalStock }) }}
                  </dd>
                </div>
              </dl>
              <el-alert
                v-if="selectedBook.status !== 1"
                class="book-warning"
                type="warning"
                :closable="false"
                show-icon
                :title="t('circulation.book.offShelfAlert')"
              />
              <el-alert
                v-else-if="selectedBook.availableStock <= 0"
                class="book-warning"
                type="warning"
                :closable="false"
                show-icon
                :title="t('circulation.book.outOfStockAlert')"
              />
              <el-button link type="primary" @click="clearBook">
                {{ t('circulation.book.change') }}
              </el-button>
            </div>
          </el-card>
        </div>

        <el-card shadow="never" class="section-card loan-action">
          <div class="loan-row">
            <div class="loan-fields">
              <span class="muted">{{ t('circulation.loan.period') }}</span>
              <el-input-number v-model="loanDays" :min="1" :max="365" />
              <span class="muted">{{ t('circulation.loan.days') }}</span>
            </div>
            <el-button
              type="primary"
              size="large"
              :disabled="!canCreate"
              :loading="submitting"
              @click="submitLoan"
            >
              {{ t('circulation.loan.create') }}
            </el-button>
          </div>
          <p v-if="!canCreate" class="form-hint">
            {{ t('circulation.loan.hint') }}
          </p>
        </el-card>

        <el-card v-if="selectedReader" shadow="never" class="section-card">
          <template #header>
            <div class="card-heading">
              <strong>{{ t('circulation.loan.heldBy', { name: selectedReader.name }) }}</strong>
              <el-tag size="small" type="info">{{ selectedReader.activeBorrows.length }}</el-tag>
            </div>
          </template>
          <BorrowRecordsTable
            :records="selectedReader.activeBorrows"
            :show-reader="false"
            can-return
            can-renew
            @return="handleReturn"
            @renew="handleRenew"
          />
        </el-card>
      </el-tab-pane>

      <el-tab-pane :label="t('circulation.tabs.records')" name="records">
        <el-card shadow="never" class="section-card">
          <div class="filter-bar">
            <el-input
              v-model="recordFilters.keyword"
              :placeholder="t('circulation.records.keywordPlaceholder')"
              clearable
              @keyup.enter="applyRecordFilters"
              @clear="applyRecordFilters"
            />
            <el-select
              v-model="recordFilters.status"
              :placeholder="t('circulation.records.statusPlaceholder')"
              clearable
            >
              <el-option :label="t('common.status.BORROWED')" value="BORROWED" />
              <el-option :label="t('common.status.OVERDUE')" value="OVERDUE" />
              <el-option :label="t('common.status.RETURNED')" value="RETURNED" />
            </el-select>
            <el-input
              v-model="recordFilters.readerId"
              :placeholder="t('circulation.records.readerIdPlaceholder')"
              clearable
              class="narrow-input"
              @keyup.enter="applyRecordFilters"
            />
            <el-input
              v-model="recordFilters.bookId"
              :placeholder="t('circulation.records.bookIdPlaceholder')"
              clearable
              class="narrow-input"
              @keyup.enter="applyRecordFilters"
            />
            <el-date-picker
              v-model="recordFilters.borrowDateFrom"
              type="date"
              value-format="YYYY-MM-DD"
              :placeholder="t('circulation.records.dateFromPlaceholder')"
              class="date-input"
            />
            <el-date-picker
              v-model="recordFilters.borrowDateTo"
              type="date"
              value-format="YYYY-MM-DD"
              :placeholder="t('circulation.records.dateToPlaceholder')"
              class="date-input"
            />
            <el-select v-model="recordFilters.sort" :placeholder="t('circulation.records.sortPlaceholder')">
              <el-option
                v-for="option in recordSortOptions"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
            <el-button type="primary" plain @click="applyRecordFilters">
              {{ t('common.actions.search') }}
            </el-button>
            <el-button @click="resetRecordFilters">
              {{ t('common.actions.reset') }}
            </el-button>
          </div>
        </el-card>

        <el-card shadow="never" class="section-card">
          <BorrowRecordsTable
            :records="records"
            :loading="recordsLoading"
            :error="recordsError"
            can-return
            can-renew
            @return="handleReturn"
            @renew="handleRenew"
            @retry="loadRecords"
          />
          <div class="table-footer">
            <span class="summary">
              {{ t('common.counts.records', { count: recordsTotal }, recordsTotal) }}
            </span>
            <el-pagination
              v-model:current-page="recordFilters.page"
              v-model:page-size="recordFilters.size"
              :total="recordsTotal"
              :page-sizes="[10, 20, 50]"
              layout="sizes, prev, pager, next"
              background
              @current-change="loadRecords"
              @size-change="applyRecordFilters"
            />
          </div>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.desk-tabs {
  margin-top: -6px;
}

.desk-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}

.desk-card {
  min-height: 280px;
}

.card-heading {
  display: flex;
  align-items: center;
  gap: 10px;
}

.card-heading p {
  font-size: 12px;
  margin-top: 2px;
}

.step {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-weight: 700;
  font-size: 13px;
  flex: none;
}

.picker-search {
  display: flex;
  gap: 8px;
}

.picker-empty {
  margin-top: 16px;
  color: var(--app-muted);
  font-size: 13px;
}

.result-list {
  list-style: none;
  padding: 0;
  margin: 14px 0 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.result-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
  padding: 10px 12px;
}

.result-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
  font-size: 13px;
}

.result-main strong {
  font-size: 13.5px;
}

.result-side {
  display: flex;
  align-items: center;
  gap: 8px;
}

.stock {
  font-size: 12px;
  color: var(--app-muted);
  white-space: nowrap;
}

.selected-entity h3 {
  font-size: 17px;
  font-weight: 650;
}

.entity-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.entity-head p {
  margin-top: 3px;
  font-size: 12px;
}

.entity-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 18px 0;
}

.entity-meta dt {
  font-size: 10.5px;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: var(--app-muted);
}

.entity-meta dd {
  margin: 3px 0 0;
  font-size: 13px;
}

.loan-action {
  margin-top: 18px;
}

.book-warning {
  margin-bottom: 12px;
}

.narrow-input {
  width: 120px;
}

.date-input {
  width: 150px;
}

.loan-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.loan-fields {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}

@media (max-width: 960px) {
  .desk-grid {
    grid-template-columns: 1fr;
  }
}
</style>
