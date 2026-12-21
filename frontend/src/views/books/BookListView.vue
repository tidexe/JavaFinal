<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

import BookCover from '@/components/book/BookCover.vue'
import BookFormDialog from '@/components/book/BookFormDialog.vue'
import CategoryManagerDialog from '@/components/book/CategoryManagerDialog.vue'
import LoadError from '@/components/common/LoadError.vue'
import { deleteBook, getBook, searchBooks } from '@/api/book'
import { getCategories } from '@/api/category'
import { useUserStore } from '@/stores/user'
import { formatDate } from '@/utils/format'

const router = useRouter()
const { t } = useI18n()
const userStore = useUserStore()

const canManage = computed(() => userStore.isStaff)
const canDelete = computed(() => userStore.isAdmin)

const loading = ref(false)
const loadError = ref(false)
const books = ref([])
const total = ref(0)
const categories = ref([])

const filters = reactive({
  keyword: '',
  categoryId: null,
  available: '',
  status: '',
  sort: 'createdAt,desc',
  page: 1,
  size: 10,
})

const formVisible = ref(false)
const editingBook = ref(null)
const categoryManagerVisible = ref(false)

const sortOptions = computed(() => [
  { label: t('books.list.sortNewest'), value: 'createdAt,desc' },
  { label: t('books.list.sortTitle'), value: 'title,asc' },
  { label: t('books.list.sortAuthor'), value: 'author,asc' },
  { label: t('books.list.sortMostAvailable'), value: 'availableStock,desc' },
])

const rangeLabel = computed(() => {
  if (!total.value) return t('books.list.noResults')
  const start = (filters.page - 1) * filters.size + 1
  const end = Math.min(filters.page * filters.size, total.value)
  return t('books.list.range', { start, end, total: total.value })
})

async function loadBooks() {
  loading.value = true
  loadError.value = false
  try {
    const result = await searchBooks({
      keyword: filters.keyword,
      categoryId: filters.categoryId,
      available: filters.available === 'true' ? true : filters.available === 'false' ? false : null,
      status: canManage.value && filters.status !== '' ? filters.status : null,
      sort: filters.sort,
      page: filters.page,
      size: filters.size,
    })
    books.value = result.content
    total.value = result.totalElements
  } catch {
    books.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  try {
    categories.value = await getCategories()
  } catch {
    categories.value = []
  }
}

function applyFilters() {
  filters.page = 1
  loadBooks()
}

function resetFilters() {
  filters.keyword = ''
  filters.categoryId = null
  filters.available = ''
  filters.status = ''
  filters.sort = 'createdAt,desc'
  filters.page = 1
  loadBooks()
}

function openCreate() {
  editingBook.value = null
  formVisible.value = true
}

function refreshAfterCategoryChange() {
  loadCategories()
  loadBooks()
}

async function openEdit(row) {
  try {
    editingBook.value = await getBook(row.id)
    formVisible.value = true
  } catch {
    // Error toast already shown.
  }
}

async function removeBook(row) {
  try {
    await ElMessageBox.confirm(
      t('books.list.deleteConfirm', { title: row.title }),
      t('books.list.deleteTitle'),
      {
        type: 'warning',
        confirmButtonText: t('common.actions.delete'),
        cancelButtonText: t('common.actions.cancel'),
      }
    )
  } catch {
    return
  }
  try {
    await deleteBook(row.id)
    ElMessage.success(t('books.list.deleted'))
    if (books.value.length === 1 && filters.page > 1) {
      filters.page -= 1
    }
    loadBooks()
  } catch {
    // Conflict (borrow history exists) is explained by the API message.
  }
}

function lendBook(row) {
  router.push({ name: 'circulation', query: { bookId: row.id } })
}

onMounted(() => {
  loadBooks()
  loadCategories()
})
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>{{ t('books.list.title') }}</h1>
        <p>{{ t('books.list.subtitle') }}</p>
      </div>
      <div v-if="canManage" class="header-actions">
        <el-button @click="categoryManagerVisible = true">
          {{ t('books.categories.manage') }}
        </el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">
          {{ t('books.list.addBook') }}
        </el-button>
      </div>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          :placeholder="t('books.list.keywordPlaceholder')"
          clearable
          @keyup.enter="applyFilters"
          @clear="applyFilters"
        />
        <el-tree-select
          v-model="filters.categoryId"
          :data="categories"
          :props="{ label: 'name', children: 'children' }"
          node-key="id"
          check-strictly
          clearable
          default-expand-all
          :placeholder="t('books.list.allCategories')"
        />
        <el-select v-model="filters.available" :placeholder="t('books.list.availability')" clearable>
          <el-option :label="t('books.list.availableOnly')" value="true" />
          <el-option :label="t('books.list.outOfStock')" value="false" />
        </el-select>
        <el-select
          v-if="canManage"
          v-model="filters.status"
          :placeholder="t('books.list.shelfStatus')"
          clearable
        >
          <el-option :label="t('common.shelfStatus.on')" :value="1" />
          <el-option :label="t('common.shelfStatus.off')" :value="0" />
        </el-select>
        <el-select v-model="filters.sort" :placeholder="t('books.list.sort')">
          <el-option
            v-for="option in sortOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
        <el-button type="primary" plain @click="applyFilters">
          {{ t('common.actions.search') }}
        </el-button>
        <el-button @click="resetFilters">{{ t('common.actions.reset') }}</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <el-table v-loading="loading" :data="books" row-key="id">
        <el-table-column :label="t('books.list.columns.book')" min-width="280">
          <template #default="{ row }">
            <div class="cover-cell">
              <BookCover :src="row.coverUrl" :title="row.title" :size="42" />
              <div>
                <router-link class="title title-link" :to="`/books/${row.id}`">
                  {{ row.title }}
                </router-link>
                <div class="subtitle">{{ row.author }}</div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="isbn" :label="t('books.list.columns.isbn')" width="158" />

        <el-table-column :label="t('books.list.columns.category')" width="130">
          <template #default="{ row }">{{ row.categoryName || '—' }}</template>
        </el-table-column>

        <el-table-column :label="t('books.list.columns.stock')" width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'stock-empty': row.availableStock === 0 }">
              {{ row.availableStock }} / {{ row.totalStock }}
            </span>
          </template>
        </el-table-column>

        <el-table-column :label="t('books.list.columns.shelf')" width="110">
          <template #default="{ row }">{{ row.location || '—' }}</template>
        </el-table-column>

        <el-table-column :label="t('books.list.columns.published')" width="110">
          <template #default="{ row }">{{ formatDate(row.publishDate) }}</template>
        </el-table-column>

        <el-table-column :label="t('books.list.columns.status')" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? t('common.shelfStatus.on') : t('common.shelfStatus.off') }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column :label="t('books.list.columns.actions')" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="router.push(`/books/${row.id}`)">
              {{ t('common.actions.view') }}
            </el-button>
            <el-button v-if="canManage && row.status === 1 && row.availableStock > 0" link type="success" size="small" @click="lendBook(row)">
              {{ t('books.list.lend') }}
            </el-button>
            <el-button v-if="canManage" link type="primary" size="small" @click="openEdit(row)">
              {{ t('common.actions.edit') }}
            </el-button>
            <el-button v-if="canDelete" link type="danger" size="small" @click="removeBook(row)">
              {{ t('common.actions.delete') }}
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <LoadError v-if="loadError" @retry="loadBooks" />
          <el-empty v-else :description="t('books.list.empty')" :image-size="90" />
        </template>
      </el-table>

      <div class="table-footer">
        <span class="summary">{{ rangeLabel }}</span>
        <el-pagination
          v-model:current-page="filters.page"
          v-model:page-size="filters.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          background
          @current-change="loadBooks"
          @size-change="applyFilters"
        />
      </div>
    </el-card>

    <BookFormDialog
      v-model="formVisible"
      :book="editingBook"
      :categories="categories"
      @saved="loadBooks"
    />

    <CategoryManagerDialog
      v-model="categoryManagerVisible"
      @changed="refreshAfterCategoryChange"
    />
  </div>
</template>

<style scoped>
.header-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.stock-empty {
  color: #c45656;
  font-weight: 600;
}
</style>
