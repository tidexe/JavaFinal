<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { register } from '@/api/auth'

const router = useRouter()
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
    callback(new Error('Passwords do not match'))
  } else {
    callback()
  }
}

const rules = {
  username: [
    { required: true, message: 'Username is required', trigger: 'blur' },
    { min: 4, max: 20, message: 'Use 4–20 characters', trigger: 'blur' },
  ],
  password: [
    { required: true, message: 'Password is required', trigger: 'blur' },
    { min: 8, max: 72, message: 'Use at least 8 characters', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: 'Confirm your password', trigger: 'blur' },
    { validator: validateConfirm, trigger: 'blur' },
  ],
  name: [{ required: true, message: 'Name is required', trigger: 'blur' }],
  email: [{ type: 'email', message: 'Enter a valid email address', trigger: 'blur' }],
}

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
    ElMessage.success(`Account created — your card number is ${result.cardNo}`)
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
    <div class="register-card">
      <router-link to="/login" class="back">← Back to sign in</router-link>
      <h1>Create a reader account</h1>
      <p class="muted">
        Self-registration creates a reader card. Librarians are provisioned by an administrator.
      </p>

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
            <el-form-item label="Username" prop="username">
              <el-input v-model="form.username" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Full name" prop="name">
              <el-input v-model="form.name" maxlength="50" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="Password" prop="password">
              <el-input v-model="form.password" type="password" show-password />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Confirm password" prop="confirmPassword">
              <el-input v-model="form.confirmPassword" type="password" show-password />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="Email" prop="email">
          <el-input v-model="form.email" maxlength="100" placeholder="you@example.com" />
        </el-form-item>
        <el-form-item label="Phone">
          <el-input v-model="form.phone" maxlength="20" placeholder="13800000000" />
        </el-form-item>

        <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
          Create account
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
