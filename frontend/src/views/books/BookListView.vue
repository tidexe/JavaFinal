<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

import BookCover from '@/components/book/BookCover.vue'
import BookFormDialog from '@/components/book/BookFormDialog.vue'
import { deleteBook, getBook, searchBooks } from '@/api/book'
import { getCategories } from '@/api/category'
import { useUserStore } from '@/stores/user'
import { formatDate } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()

const canManage = computed(() => userStore.isStaff)
const canDelete = computed(() => userStore.isAdmin)

const loading = ref(false)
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

const sortOptions = [
  { label: 'Newest first', value: 'createdAt,desc' },
  { label: 'Title A–Z', value: 'title,asc' },
  { label: 'Author A–Z', value: 'author,asc' },
  { label: 'Most available', value: 'availableStock,desc' },
]

const rangeLabel = computed(() => {
  if (!total.value) return 'No results'
  const start = (filters.page - 1) * filters.size + 1
  const end = Math.min(filters.page * filters.size, total.value)
  return `Showing ${start}–${end} of ${total.value}`
})

async function loadBooks() {
  loading.value = true
  try {
    const result = await searchBooks({
      keyword: filters.keyword,
      categoryId: filters.categoryId,
      available: filters.available === 'true' ? true : null,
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
      `Delete “${row.title}” from the catalogue? This cannot be undone.`,
      'Delete book',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch {
    return
  }
  try {
    await deleteBook(row.id)
    ElMessage.success('Book deleted')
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
        <h1>Catalogue</h1>
        <p>Search the shelves by title, author, ISBN or publisher.</p>
      </div>
      <el-button v-if="canManage" type="primary" :icon="Plus" @click="openCreate">
        Add book
      </el-button>
    </header>

    <el-card shadow="never" class="section-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="Title, author, ISBN, publisher"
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
          placeholder="All categories"
        />
        <el-select v-model="filters.available" placeholder="Availability" clearable>
          <el-option label="Available only" value="true" />
        </el-select>
        <el-select v-if="canManage" v-model="filters.status" placeholder="Shelf status" clearable>
          <el-option label="On shelf" :value="1" />
          <el-option label="Off shelf" :value="0" />
        </el-select>
        <el-select v-model="filters.sort" placeholder="Sort">
          <el-option v-for="option in sortOptions" :key="option.value" :label="option.label" :value="option.value" />
        </el-select>
        <el-button type="primary" plain @click="applyFilters">Search</el-button>
        <el-button @click="resetFilters">Reset</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section-card">
      <el-table v-loading="loading" :data="books" row-key="id">
        <el-table-column label="Book" min-width="280">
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

        <el-table-column prop="isbn" label="ISBN" width="158" />

        <el-table-column label="Category" width="130">
          <template #default="{ row }">{{ row.categoryName || '—' }}</template>
        </el-table-column>

        <el-table-column label="Stock" width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'stock-empty': row.availableStock === 0 }">
              {{ row.availableStock }} / {{ row.totalStock }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="Shelf" width="110">
          <template #default="{ row }">{{ row.location || '—' }}</template>
        </el-table-column>

        <el-table-column label="Published" width="110">
          <template #default="{ row }">{{ formatDate(row.publishDate) }}</template>
        </el-table-column>

        <el-table-column label="Status" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? 'On shelf' : 'Off shelf' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="Actions" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="router.push(`/books/${row.id}`)">
              View
            </el-button>
            <el-button v-if="canManage && row.status === 1 && row.availableStock > 0" link type="success" size="small" @click="lendBook(row)">
              Lend
            </el-button>
            <el-button v-if="canManage" link type="primary" size="small" @click="openEdit(row)">
              Edit
            </el-button>
            <el-button v-if="canDelete" link type="danger" size="small" @click="removeBook(row)">
              Delete
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="No books match your filters" :image-size="90" />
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
  </div>
</template>

<style scoped>
.stock-empty {
  color: #c45656;
  font-weight: 600;
}
</style>
