<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

import { updateReader } from '@/api/reader'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  reader: { type: Object, default: null },
})

const emit = defineEmits(['update:modelValue', 'saved'])

const formRef = ref()
const saving = ref(false)

const form = reactive({
  name: '',
  email: '',
  phone: '',
  maxBorrow: 5,
})

const rules = {
  name: [{ required: true, message: 'Name is required', trigger: 'blur' }],
  email: [{ type: 'email', message: 'Enter a valid email address', trigger: 'blur' }],
  maxBorrow: [{ required: true, message: 'Borrow quota is required', trigger: 'change' }],
}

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
    ElMessage.success('Reader profile updated')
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
    title="Edit reader"
    width="480px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="Name" prop="name">
        <el-input v-model="form.name" maxlength="50" />
      </el-form-item>
      <el-form-item label="Email" prop="email">
        <el-input v-model="form.email" maxlength="100" />
      </el-form-item>
      <el-form-item label="Phone">
        <el-input v-model="form.phone" maxlength="20" />
      </el-form-item>
      <el-form-item label="Borrow quota" prop="maxBorrow">
        <el-input-number v-model="form.maxBorrow" :min="1" :max="50" style="width: 100%" />
        <div class="form-hint">Maximum number of books on loan at the same time.</div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">Cancel</el-button>
      <el-button type="primary" :loading="saving" @click="submit">Save changes</el-button>
    </template>
  </el-dialog>
</template>
