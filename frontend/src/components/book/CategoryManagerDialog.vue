<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import LoadError from '@/components/common/LoadError.vue'
import {
  createCategory,
  deleteCategory,
  getCategories,
  updateCategory,
} from '@/api/category'
import { useUserStore } from '@/stores/user'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'changed'])
const { t } = useI18n()
const userStore = useUserStore()

const isAdmin = computed(() => userStore.isAdmin)

const loading = ref(false)
const loadError = ref(false)
const categories = ref([])

const formRef = ref()
const formVisible = ref(false)
const saving = ref(false)
const editing = ref(null)

const form = reactive({
  name: '',
  code: '',
  parentId: null,
  sortOrder: 0,
})

const formTitle = computed(() =>
  editing.value ? t('books.categories.form.editTitle') : t('books.categories.form.createTitle')
)

const rules = computed(() => ({
  name: [
    {
      required: true,
      message: t('books.categories.validation.nameRequired'),
      trigger: 'blur',
    },
  ],
  code: [
    {
      required: true,
      message: t('books.categories.validation.codeRequired'),
      trigger: 'blur',
    },
  ],
}))

const parentOptions = computed(() => {
  if (!editing.value) return categories.value
  return removeSubtree(categories.value, editing.value.id)
})

function removeSubtree(nodes, id) {
  return nodes
    .filter((node) => node.id !== id)
    .map((node) => ({
      ...node,
      children: node.children ? removeSubtree(node.children, id) : [],
    }))
}

async function loadCategories() {
  loading.value = true
  loadError.value = false
  try {
    categories.value = await getCategories()
  } catch {
    categories.value = []
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function openCreate(parentId = null) {
  editing.value = null
  form.name = ''
  form.code = ''
  form.parentId = parentId
  form.sortOrder = 0
  formVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(category) {
  editing.value = category
  form.name = category.name || ''
  form.code = category.code || ''
  form.parentId = category.parentId ?? null
  form.sortOrder = category.sortOrder ?? 0
  formVisible.value = true
  formRef.value?.clearValidate()
}

function closeForm() {
  formVisible.value = false
  editing.value = null
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    if (editing.value) {
      const payload = {
        name: form.name,
        code: form.code,
        sortOrder: Number(form.sortOrder) || 0,
      }
      if (form.parentId) {
        payload.parentId = form.parentId
      } else if (editing.value.parentId != null) {
        payload.clearParent = true
      }
      await updateCategory(editing.value.id, payload)
      ElMessage.success(t('books.categories.updated'))
    } else {
      await createCategory({
        name: form.name,
        code: form.code,
        parentId: form.parentId || null,
        sortOrder: Number(form.sortOrder) || 0,
      })
      ElMessage.success(t('books.categories.created'))
    }
    closeForm()
    await loadCategories()
    emit('changed')
  } catch {
    // Errors are surfaced by the HTTP interceptor.
  } finally {
    saving.value = false
  }
}

async function remove(category) {
  try {
    await ElMessageBox.confirm(
      t('books.categories.deleteConfirm', { name: category.name }),
      t('books.categories.deleteTitle'),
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
    await deleteCategory(category.id)
    ElMessage.success(t('books.categories.deleted'))
    if (editing.value?.id === category.id) closeForm()
    await loadCategories()
    emit('changed')
  } catch {
    // Conflict (children or books exist) is explained by the API message.
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    closeForm()
    loadCategories()
  }
)
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="t('books.categories.title')"
    width="720px"
    class="category-manager"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="manager-head">
      <p class="muted">{{ t('books.categories.subtitle') }}</p>
      <el-button type="primary" plain size="small" @click="openCreate(null)">
        {{ t('books.categories.addTop') }}
      </el-button>
    </div>

    <el-card v-if="formVisible" shadow="never" class="category-form-card">
      <template #header>
        <strong>{{ formTitle }}</strong>
      </template>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item :label="t('books.categories.form.name')" prop="name">
              <el-input v-model="form.name" maxlength="50" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item :label="t('books.categories.form.code')" prop="code">
              <el-input v-model="form.code" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item :label="t('books.categories.form.sortOrder')">
              <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item :label="t('books.categories.form.parent')">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            :props="{ label: 'name', children: 'children' }"
            node-key="id"
            check-strictly
            clearable
            default-expand-all
            :placeholder="t('books.categories.form.parentPlaceholder')"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <div class="form-actions">
        <el-button @click="closeForm">{{ t('common.actions.cancel') }}</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ editing ? t('books.categories.form.submitEdit') : t('books.categories.form.submitCreate') }}
        </el-button>
      </div>
    </el-card>

    <div v-loading="loading" class="category-tree-wrap">
      <LoadError v-if="loadError" @retry="loadCategories" />
      <el-empty
        v-else-if="!loading && !categories.length"
        :description="t('books.categories.empty')"
        :image-size="70"
      />
      <el-tree
        v-else
        :data="categories"
        :props="{ label: 'name', children: 'children' }"
        node-key="id"
        default-expand-all
        :expand-on-click-node="false"
      >
        <template #default="{ data }">
          <div class="category-node">
            <div class="category-main">
              <strong>{{ data.name }}</strong>
              <span class="category-code">{{ data.code }}</span>
              <span class="muted">#{{ data.sortOrder }}</span>
            </div>
            <div class="category-actions">
              <el-button link type="primary" size="small" @click="openCreate(data.id)">
                {{ t('books.categories.addChild') }}
              </el-button>
              <el-button link type="primary" size="small" @click="openEdit(data)">
                {{ t('common.actions.edit') }}
              </el-button>
              <el-button
                v-if="isAdmin"
                link
                type="danger"
                size="small"
                @click="remove(data)"
              >
                {{ t('common.actions.delete') }}
              </el-button>
            </div>
          </div>
        </template>
      </el-tree>
    </div>
  </el-dialog>
</template>

<style scoped>
.manager-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.manager-head .muted {
  font-size: 12.5px;
}

.category-form-card {
  margin-bottom: 14px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.category-tree-wrap {
  min-height: 160px;
}

.category-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding-right: 8px;
}

.category-main {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  min-width: 0;
}

.category-code {
  font-size: 11.5px;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--app-canvas);
  color: var(--app-muted);
}

.category-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: none;
}
</style>
