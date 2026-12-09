<script setup>
import { computed, onMounted, ref } from 'vue'

import { useUserStore } from '@/stores/user'
import { initials } from '@/utils/format'

const userStore = useUserStore()
const loading = ref(false)

const reader = computed(() => userStore.reader)

const quotaPercent = computed(() => {
  if (!reader.value?.maxBorrow) return 0
  return Math.min(100, Math.round((reader.value.borrowingCount / reader.value.maxBorrow) * 100))
})

async function loadProfile() {
  loading.value = true
  try {
    await userStore.fetchMe()
  } catch {
    // Session errors are handled globally.
  } finally {
    loading.value = false
  }
}

onMounted(loadProfile)
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h1>My profile</h1>
        <p>Your library card and account details.</p>
      </div>
      <el-button :loading="loading" @click="loadProfile">Refresh</el-button>
    </header>

    <el-card v-loading="loading" shadow="never" class="section-card profile-card">
      <div class="profile-head">
        <el-avatar :size="64" class="profile-avatar">{{ initials(reader?.name || userStore.displayName) }}</el-avatar>
        <div class="profile-identity">
          <h2>{{ reader?.name || userStore.displayName }}</h2>
          <p class="muted">{{ userStore.user?.username }} · {{ userStore.role }}</p>
        </div>
        <el-tag :type="reader?.status === 1 ? 'success' : 'info'">
          {{ reader?.status === 1 ? 'Active member' : 'Disabled' }}
        </el-tag>
      </div>

      <div v-if="reader" class="profile-body">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="Card number">{{ reader.cardNo }}</el-descriptions-item>
          <el-descriptions-item label="Borrow quota">{{ reader.maxBorrow }} books</el-descriptions-item>
          <el-descriptions-item label="Email">{{ reader.email || '—' }}</el-descriptions-item>
          <el-descriptions-item label="Phone">{{ reader.phone || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="quota-block">
          <div class="quota-label">
            <span>Loan slots in use</span>
            <strong>{{ reader.borrowingCount }} / {{ reader.maxBorrow }}</strong>
          </div>
          <el-progress :percentage="quotaPercent" :show-text="false" :stroke-width="8" />
          <p class="form-hint">
            Contact a librarian if your name, email, phone or quota needs updating.
          </p>
        </div>
      </div>

      <el-alert
        v-else
        type="warning"
        :closable="false"
        show-icon
        title="No reader profile linked to this account"
        description="Ask a librarian to create a reader card for you."
      />
    </el-card>

    <el-card shadow="never" class="section-card">
      <template #header><strong>Quick links</strong></template>
      <div class="quick-links">
        <router-link to="/my-borrows" class="quick-link">
          <strong>My borrows</strong>
          <span class="muted">Renew loans and check due dates</span>
        </router-link>
        <router-link to="/my-fines" class="quick-link">
          <strong>My fines</strong>
          <span class="muted">See any overdue charges</span>
        </router-link>
        <router-link to="/books" class="quick-link">
          <strong>Catalogue</strong>
          <span class="muted">Browse the shelves</span>
        </router-link>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.profile-card {
  padding: 4px;
}

.profile-head {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 10px 6px 22px;
  border-bottom: 1px solid var(--app-border);
  flex-wrap: wrap;
}

.profile-avatar {
  background: #2f5d50;
  font-size: 20px;
  font-weight: 650;
  flex: none;
}

.profile-identity {
  flex: 1;
  min-width: 180px;
}

.profile-identity h2 {
  font-size: 22px;
  font-weight: 650;
}

.profile-identity p {
  margin-top: 3px;
  font-size: 12px;
}

.profile-body {
  padding-top: 24px;
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.quota-block {
  max-width: 420px;
}

.quota-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 8px;
}

.quota-label strong {
  color: var(--el-color-primary);
}

.quick-links {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}

.quick-link {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 14px 16px;
  border: 1px solid var(--app-border);
  border-radius: 10px;
  text-decoration: none;
  color: var(--app-ink);
  font-size: 13px;
  transition: border-color 0.15s ease;
}

.quick-link:hover {
  border-color: var(--el-color-primary-light-6);
  background: var(--el-color-primary-light-9);
}
</style>
