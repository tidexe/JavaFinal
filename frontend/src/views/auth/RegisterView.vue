<script setup>
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import LocaleSwitch from '@/components/common/LocaleSwitch.vue'
import { register } from '@/api/auth'

const router = useRouter()
const { t } = useI18n()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  name: '',
  email: '',
  phone: '',
})

const validateConfirm = (rule, value, callback) => {
  if (value !== form.password) {
    callback(new Error(t('auth.register.validation.mismatch')))
  } else {
    callback()
  }
}

const rules = computed(() => ({
  username: [
    { required: true, message: t('auth.register.validation.usernameRequired'), trigger: 'blur' },
    { min: 4, max: 20, message: t('auth.register.validation.usernameLength'), trigger: 'blur' },
  ],
  password: [
    { required: true, message: t('auth.register.validation.passwordRequired'), trigger: 'blur' },
    { min: 8, max: 72, message: t('auth.register.validation.passwordLength'), trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: t('auth.register.validation.confirmRequired'), trigger: 'blur' },
    { validator: validateConfirm, trigger: 'blur' },
  ],
  name: [
    { required: true, message: t('auth.register.validation.nameRequired'), trigger: 'blur' },
  ],
  email: [
    { type: 'email', message: t('auth.register.validation.emailInvalid'), trigger: 'blur' },
  ],
}))

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const result = await register({
      username: form.username,
      password: form.password,
      name: form.name,
      email: form.email || null,
      phone: form.phone || null,
    })
    ElMessage.success(t('auth.register.success', { cardNo: result.cardNo }))
    router.push({ name: 'login', query: { username: form.username } })
  } catch {
    // Errors are surfaced by the HTTP interceptor.
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="register-page">
    <LocaleSwitch class="auth-locale" />
    <div class="register-card">
      <router-link to="/login" class="back">{{ t('auth.register.backToLogin') }}</router-link>
      <h1>{{ t('auth.register.title') }}</h1>
      <p class="muted">{{ t('auth.register.subtitle') }}</p>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="register-form"
        @submit.prevent="submit"
      >
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('auth.register.username')" prop="username">
              <el-input v-model="form.username" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('auth.register.fullName')" prop="name">
              <el-input v-model="form.name" maxlength="50" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('auth.register.password')" prop="password">
              <el-input v-model="form.password" type="password" show-password />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('auth.register.confirmPassword')" prop="confirmPassword">
              <el-input v-model="form.confirmPassword" type="password" show-password />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item :label="t('auth.register.email')" prop="email">
          <el-input v-model="form.email" maxlength="100" placeholder="you@example.com" />
        </el-form-item>
        <el-form-item :label="t('auth.register.phone')">
          <el-input v-model="form.phone" maxlength="20" placeholder="13800000000" />
        </el-form-item>

        <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
          {{ t('auth.register.submit') }}
        </el-button>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.register-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 48px 20px;
  background:
    radial-gradient(800px 400px at 80% 0%, rgba(47, 93, 80, 0.12), transparent 60%),
    #f4f6f5;
  position: relative;
}

.auth-locale {
  position: absolute;
  top: 14px;
  right: 18px;
  z-index: 5;
}

.register-card {
  width: 100%;
  max-width: 620px;
  background: #ffffff;
  border: 1px solid var(--app-border);
  border-radius: 16px;
  padding: 36px 40px 40px;
  box-shadow: 0 24px 60px -32px rgba(18, 33, 29, 0.3);
}

.back {
  font-size: 12px;
  color: var(--app-muted);
  text-decoration: none;
}

.register-card h1 {
  margin-top: 16px;
  font-size: 26px;
  font-weight: 650;
}

.register-card .muted {
  margin-top: 6px;
  font-size: 13px;
}

.register-form {
  margin-top: 26px;
}

.submit {
  width: 100%;
  margin-top: 6px;
}

@media (max-width: 560px) {
  .register-card {
    padding: 28px 22px;
  }
}
</style>
