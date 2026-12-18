<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import { createBook, updateBook } from '@/api/book'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  book: { type: Object, default: null },
  categories: { type: Array, default: () => [] },
})

const emit = defineEmits(['update:modelValue', 'saved'])
const { t } = useI18n()

const formRef = ref()
const saving = ref(false)
const isEdit = computed(() => Boolean(props.book?.id))

const form = reactive({
  isbn: '',
  title: '',
  author: '',
  publisher: '',
  publishDate: '',
  categoryId: null,
  totalStock: 1,
  coverUrl: '',
  location: '',
  description: '',
  status: 1,
})

const rules = computed(() => ({
  isbn: [
    { required: true, message: t('books.form.validation.isbnRequired'), trigger: 'blur' },
  ],
  title: [
    { required: true, message: t('books.form.validation.titleRequired'), trigger: 'blur' },
  ],
  author: [
    { required: true, message: t('books.form.validation.authorRequired'), trigger: 'blur' },
  ],
  categoryId: [
    { required: true, message: t('books.form.validation.categoryRequired'), trigger: 'change' },
  ],
  totalStock: [
    {
      required: true,
      message: t('books.form.validation.totalStockRequired'),
      trigger: 'change',
    },
  ],
}))

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    const source = props.book
    form.isbn = source?.isbn || ''
    form.title = source?.title || ''
    form.author = source?.author || ''
    form.publisher = source?.publisher || ''
    form.publishDate = source?.publishDate || ''
    form.categoryId = source?.categoryId ?? null
    form.totalStock = source?.totalStock ?? 1
    form.coverUrl = source?.coverUrl || ''
    form.location = source?.location || ''
    form.description = source?.description || ''
    form.status = source?.status ?? 1
    formRef.value?.clearValidate()
  }
)

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const payload = {
      ...form,
      totalStock: Number(form.totalStock),
      status: Number(form.status),
    }
    if (isEdit.value) {
      await updateBook(props.book.id, payload)
      ElMessage.success(t('books.form.updated'))
    } else {
      await createBook(payload)
      ElMessage.success(t('books.form.created'))
    }
    emit('saved')
    close()
  } catch {
    // Errors are surfaced by the HTTP interceptor.
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? t('books.form.editTitle') : t('books.form.createTitle')"
    width="660px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item :label="t('books.form.isbn')" prop="isbn">
        <el-input v-model="form.isbn" maxlength="20" placeholder="978-7-111-12345-6" />
      </el-form-item>
      <el-form-item :label="t('books.form.title')" prop="title">
        <el-input v-model="form.title" maxlength="200" placeholder="Clean Code" />
      </el-form-item>
      <el-form-item :label="t('books.form.author')" prop="author">
        <el-input v-model="form.author" maxlength="100" placeholder="Robert C. Martin" />
      </el-form-item>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item :label="t('books.form.publisher')">
            <el-input v-model="form.publisher" maxlength="100" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item :label="t('books.form.publishDate')">
            <el-date-picker
              v-model="form.publishDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="yyyy-MM-dd"
              style="width: 100%"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item :label="t('books.form.category')" prop="categoryId">
            <el-tree-select
              v-model="form.categoryId"
              :data="categories"
              :props="{ label: 'name', children: 'children' }"
              node-key="id"
              check-strictly
              default-expand-all
              :placeholder="t('books.form.selectCategory')"
              style="width: 100%"
            />
          </el-form-item>
        </el-col>
        <el-col :span="6">
          <el-form-item :label="t('books.form.totalStock')" prop="totalStock">
            <el-input-number v-model="form.totalStock" :min="0" :max="9999" style="width: 100%" />
          </el-form-item>
        </el-col>
        <el-col :span="6">
          <el-form-item :label="t('books.form.status')">
            <el-select v-model="form.status">
              <el-option :label="t('common.shelfStatus.on')" :value="1" />
              <el-option :label="t('common.shelfStatus.off')" :value="0" />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item :label="t('books.form.coverUrl')">
            <el-input v-model="form.coverUrl" maxlength="255" placeholder="/covers/101.jpg" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item :label="t('books.form.shelfLocation')">
            <el-input v-model="form.location" maxlength="50" placeholder="A2-03-11" />
          </el-form-item>
        </el-col>
      </el-row>

      <el-form-item :label="t('books.form.description')">
        <el-input v-model="form.description" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">{{ t('common.actions.cancel') }}</el-button>
      <el-button type="primary" :loading="saving" @click="submit">
        {{ isEdit ? t('books.form.submitEdit') : t('books.form.submitCreate') }}
      </el-button>
    </template>
  </el-dialog>
</template>
