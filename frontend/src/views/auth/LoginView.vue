<script setup>
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import LocaleSwitch from '@/components/common/LocaleSwitch.vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { t } = useI18n()

const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: route.query.username || '',
  password: '',
})

const rules = computed(() => ({
  username: [{ required: true, message: t('auth.login.validation.usernameRequired'), trigger: 'blur' }],
  password: [{ required: true, message: t('auth.login.validation.passwordRequired'), trigger: 'blur' }],
}))

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await userStore.login({ username: form.username, password: form.password })
    ElMessage.success(t('auth.login.welcome', { name: userStore.displayName }))
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : null
    router.push(redirect || userStore.homeRoute)
  } catch {
    // Errors are surfaced by the HTTP interceptor.
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <LocaleSwitch class="auth-locale" />
    <section class="auth-story">
      <div class="story-brand">
        <span class="story-mark">L</span>
        <span>{{ t('auth.brandName') }}</span>
      </div>
      <div class="story-copy">
        <p class="eyebrow">{{ t('auth.login.heroEyebrow') }}</p>
        <h1>{{ t('auth.login.heroTitle') }}</h1>
        <p class="lede">{{ t('auth.login.heroLede') }}</p>
      </div>
      <div class="story-foot">{{ t('auth.login.heroFoot') }}</div>
    </section>

    <section class="auth-panel">
      <div class="auth-card">
        <h2>{{ t('auth.login.title') }}</h2>
        <p class="muted">{{ t('auth.login.subtitle') }}</p>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="auth-form"
          @submit.prevent="submit"
        >
          <el-form-item :label="t('auth.login.username')" prop="username">
            <el-input v-model="form.username" size="large" autocomplete="username" />
          </el-form-item>
          <el-form-item :label="t('auth.login.password')" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              size="large"
              show-password
              autocomplete="current-password"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
            {{ t('auth.login.submit') }}
          </el-button>
        </el-form>

        <div class="auth-links">
          <span class="muted">{{ t('auth.login.newReader') }}</span>
          <router-link to="/register">{{ t('auth.login.createAccount') }}</router-link>
        </div>

        <div class="demo-box">
          <strong>{{ t('auth.login.demoTitle') }}</strong>
          <span>{{ t('auth.login.demoAccounts') }}</span>
          <span>{{ t('auth.login.demoPasswordLabel') }}: ChangeMe123!</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(360px, 1fr) minmax(420px, 520px);
  background: #f6f8f7;
  position: relative;
}

.auth-locale {
  position: absolute;
  top: 14px;
  right: 18px;
  z-index: 5;
}

.auth-story {
  background:
    radial-gradient(900px 500px at 15% 10%, rgba(216, 180, 106, 0.2), transparent 60%),
    linear-gradient(160deg, #0f1d19 0%, #1d3a32 60%, #24483d 100%);
  color: #f2f7f5;
  padding: 48px 56px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.story-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  letter-spacing: 0.2px;
}

.story-mark {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #d8b46a;
  color: #1b302a;
  font-weight: 700;
  font-size: 19px;
}

.story-copy {
  max-width: 520px;
}

.eyebrow {
  font-size: 11px;
  letter-spacing: 2px;
  text-transform: uppercase;
  color: #d8b46a;
  margin-bottom: 18px;
}

.story-copy h1 {
  font-size: 46px;
  line-height: 1.08;
  letter-spacing: -1px;
  font-weight: 600;
}

.lede {
  margin-top: 18px;
  color: #b8cbc4;
  font-size: 15px;
  line-height: 1.7;
  max-width: 420px;
}

.story-foot {
  color: #7f978f;
  font-size: 12px;
  letter-spacing: 1px;
  text-transform: uppercase;
}

.auth-panel {
  display: grid;
  place-items: center;
  padding: 40px 32px;
}

.auth-card {
  width: 100%;
  max-width: 380px;
}

.auth-card h2 {
  font-size: 26px;
  font-weight: 650;
}

.auth-card .muted {
  margin-top: 6px;
  font-size: 13px;
}

.auth-form {
  margin-top: 26px;
}

.submit {
  width: 100%;
  margin-top: 4px;
}

.auth-links {
  display: flex;
  justify-content: center;
  gap: 6px;
  margin-top: 18px;
  font-size: 13px;
}

.auth-links a {
  color: var(--el-color-primary);
  text-decoration: none;
  font-weight: 600;
}

.demo-box {
  margin-top: 28px;
  border: 1px dashed #cbd8d3;
  border-radius: 10px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12px;
  color: var(--app-muted);
  background: #ffffff;
}

.demo-box strong {
  color: var(--app-ink);
  font-size: 12px;
}

@media (max-width: 900px) {
  .auth-page {
    grid-template-columns: 1fr;
  }

  .auth-story {
    padding: 32px;
    min-height: 260px;
  }

  .story-copy h1 {
    font-size: 32px;
    margin-top: 24px;
  }

  .story-foot {
    display: none;
  }

  .auth-panel {
    padding: 32px 20px 48px;
  }
}
</style>
