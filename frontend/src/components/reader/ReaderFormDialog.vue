<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import { updateReader } from '@/api/reader'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  reader: { type: Object, default: null },
})

const emit = defineEmits(['update:modelValue', 'saved'])
const { t } = useI18n()

const formRef = ref()
const saving = ref(false)

const form = reactive({
  name: '',
  email: '',
  phone: '',
  maxBorrow: 5,
})

const rules = computed(() => ({
  name: [
    {
      required: true,
      message: t('readers.form.validation.nameRequired'),
      trigger: 'blur',
    },
  ],
  email: [
    {
      type: 'email',
      message: t('readers.form.validation.emailInvalid'),
      trigger: 'blur',
    },
  ],
  maxBorrow: [
    {
      required: true,
      message: t('readers.form.validation.quotaRequired'),
      trigger: 'change',
    },
  ],
}))

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    const source = props.reader
    form.name = source?.name || ''
    form.email = source?.email || ''
    form.phone = source?.phone || ''
    form.maxBorrow = source?.maxBorrow ?? 5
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
    await updateReader(props.reader.id, {
      name: form.name,
      email: form.email,
      phone: form.phone,
      maxBorrow: Number(form.maxBorrow),
    })
    ElMessage.success(t('readers.updated'))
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
    :title="t('readers.form.title')"
    width="480px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item :label="t('readers.form.name')" prop="name">
        <el-input v-model="form.name" maxlength="50" />
      </el-form-item>
      <el-form-item :label="t('readers.form.email')" prop="email">
        <el-input v-model="form.email" maxlength="100" />
      </el-form-item>
      <el-form-item :label="t('readers.form.phone')">
        <el-input v-model="form.phone" maxlength="20" />
      </el-form-item>
      <el-form-item :label="t('readers.description.quota')" prop="maxBorrow">
        <el-input-number v-model="form.maxBorrow" :min="1" :max="50" style="width: 100%" />
        <div class="form-hint">{{ t('readers.form.quotaHint') }}</div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">{{ t('common.actions.cancel') }}</el-button>
      <el-button type="primary" :loading="saving" @click="submit">
        {{ t('common.actions.save') }}
      </el-button>
    </template>
  </el-dialog>
</template>
