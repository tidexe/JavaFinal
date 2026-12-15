<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import BookCover from '@/components/book/BookCover.vue'
import BookFormDialog from '@/components/book/BookFormDialog.vue'
import { deleteBook, getBook } from '@/api/book'
import { getCategories } from '@/api/category'
import { useUserStore } from '@/stores/user'
import { formatDate } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const canManage = computed(() => userStore.isStaff)
const canDelete = computed(() => userStore.isAdmin)

const loading = ref(false)
const book = ref(null)
const categories = ref([])
const formVisible = ref(false)

async function loadBook() {
  loading.value = true
  try {
    book.value = await getBook(route.params.id)
  } catch {
    book.value = null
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

async function removeBook() {
  try {
    await ElMessageBox.confirm(
      `Delete “${book.value.title}” from the catalogue? This cannot be undone.`,
      'Delete book',
      { type: 'warning', confirmButtonText: 'Delete', cancelButtonText: 'Cancel' }
    )
  } catch {
    return
  }
  try {
    await deleteBook(book.value.id)
    ElMessage.success('Book deleted')
    router.push({ name: 'books' })
  } catch {
    // Conflict (borrow history exists) is explained by the API message.
  }
}

function lendBook() {
  router.push({ name: 'circulation', query: { bookId: book.value.id } })
}

onMounted(() => {
  loadBook()
  loadCategories()
})
</script>

<template>
  <div v-loading="loading" class="page">
    <header class="page-header">
      <div>
        <el-button link type="primary" @click="router.push({ name: 'books' })">
          ← Back to catalogue
        </el-button>
        <h1 class="detail-title">{{ book?.title || 'Book detail' }}</h1>
        <p v-if="book">{{ book.author }}</p>
      </div>
      <div v-if="book" class="header-actions">
        <el-button v-if="canManage && book.status === 1 && book.availableStock > 0" type="primary" @click="lendBook">
          Lend this book
        </el-button>
        <el-button v-if="canManage" @click="formVisible = true">Edit</el-button>
        <el-button v-if="canDelete" type="danger" plain @click="removeBook">Delete</el-button>
      </div>
    </header>

    <el-card v-if="book" shadow="never" class="section-card">
      <div class="detail-grid">
        <div class="cover-column">
          <BookCover :src="book.coverUrl" :title="book.title" :size="200" :radius="10" />
          <el-tag :type="book.status === 1 ? 'success' : 'info'" class="shelf-tag">
            {{ book.status === 1 ? 'On shelf' : 'Off shelf' }}
          </el-tag>
        </div>

        <div class="info-column">
          <dl class="meta-grid">
            <div>
              <dt>ISBN</dt>
              <dd>{{ book.isbn }}</dd>
            </div>
            <div>
              <dt>Category</dt>
              <dd>{{ book.categoryName || '—' }}</dd>
            </div>
            <div>
              <dt>Publisher</dt>
              <dd>{{ book.publisher || '—' }}</dd>
            </div>
            <div>
              <dt>Publish date</dt>
              <dd>{{ formatDate(book.publishDate) }}</dd>
            </div>
            <div>
              <dt>Shelf location</dt>
              <dd>{{ book.location || '—' }}</dd>
            </div>
            <div>
              <dt>Stock</dt>
              <dd>
                <strong :class="{ 'stock-empty': book.availableStock === 0 }">
                  {{ book.availableStock }}
                </strong>
                of {{ book.totalStock }} available
              </dd>
            </div>
          </dl>

          <div class="description">
            <h3>Description</h3>
            <p>{{ book.description || 'No description has been recorded for this title yet.' }}</p>
          </div>

          <el-alert
            v-if="!canManage"
            type="info"
            :closable="false"
            show-icon
            title="Borrowing is handled at the circulation desk"
            description="Ask a librarian to check this copy out for you."
          />
        </div>
      </div>
    </el-card>

    <el-empty v-else-if="!loading" description="Book not found">
      <el-button type="primary" @click="router.push({ name: 'books' })">Back to catalogue</el-button>
    </el-empty>

    <BookFormDialog
      v-if="book"
      v-model="formVisible"
      :book="book"
      :categories="categories"
      @saved="loadBook"
    />
  </div>
</template>

<style scoped>
.detail-title {
  margin-top: 10px;
  font-size: 30px;
  font-weight: 650;
  letter-spacing: -0.5px;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.cover-column {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.shelf-tag {
  align-self: flex-start;
}

.meta-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px 28px;
  margin: 0;
}

.meta-grid dt {
  font-size: 11px;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: var(--app-muted);
  margin-bottom: 4px;
}

.meta-grid dd {
  margin: 0;
  font-size: 14.5px;
}

.description {
  margin-top: 30px;
  padding-top: 24px;
  border-top: 1px solid var(--app-border);
}

.description h3 {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 10px;
}

.description p {
  color: #45524f;
  line-height: 1.75;
  font-size: 14px;
  white-space: pre-line;
}

.el-alert {
  margin-top: 28px;
}

.stock-empty {
  color: #c45656;
}

@media (max-width: 720px) {
  .meta-grid {
    grid-template-columns: 1fr;
  }
}
</style>
