<script setup>
import { computed, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Avatar,
  Clock,
  DataAnalysis,
  Money,
  Reading,
  Refresh,
  SwitchButton,
  Tickets,
  User,
} from '@element-plus/icons-vue'

import LocaleSwitch from '@/components/common/LocaleSwitch.vue'
import { useUserStore } from '@/stores/user'
import { initials } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { t } = useI18n()

const isStaff = computed(() => userStore.isStaff)
const isReader = computed(() => userStore.role === 'READER')

const activeMenu = computed(() => {
  if (route.path.startsWith('/books')) return '/books'
  return route.path
})

const pageTitle = computed(() =>
  route.meta.title ? t(route.meta.title) : t('common.brandName')
)

const roleLabel = computed(() =>
  userStore.role ? t(`common.roles.${userStore.role}`) : ''
)

onMounted(async () => {
  if (!userStore.token) return
  try {
    await userStore.fetchMe()
  } catch {
    // The response interceptor handles expired sessions; ignore transient errors.
  }
})

function handleCommand(command) {
  if (command === 'logout') {
    userStore.logout()
    ElMessage.success(t('layout.signedOut'))
    router.push({ name: 'login' })
    return
  }
  if (command === 'profile') {
    router.push({ name: 'profile' })
  }
}
</script>

<template>
  <el-container class="app-shell">
    <el-aside width="232px" class="app-aside">
      <router-link to="/" class="brand">
        <span class="brand-mark">L</span>
        <span>
          <strong class="brand-name">{{ t('common.brandName') }}</strong>
          <span class="brand-sub">{{ t('common.brandSub') }}</span>
        </span>
      </router-link>

      <el-menu
        :default-active="activeMenu"
        router
        class="app-menu"
        background-color="transparent"
        text-color="#c9d6d1"
        active-text-color="#ffffff"
      >
        <template v-if="isStaff">
          <el-menu-item index="/dashboard">
            <el-icon><DataAnalysis /></el-icon>
            <span>{{ t('layout.menu.dashboard') }}</span>
          </el-menu-item>
          <el-menu-item index="/books">
            <el-icon><Reading /></el-icon>
            <span>{{ t('layout.menu.catalogue') }}</span>
          </el-menu-item>
          <el-menu-item index="/circulation">
            <el-icon><Refresh /></el-icon>
            <span>{{ t('layout.menu.circulation') }}</span>
          </el-menu-item>
          <el-menu-item index="/overdue">
            <el-icon><Clock /></el-icon>
            <span>{{ t('layout.menu.overdue') }}</span>
          </el-menu-item>
          <el-menu-item index="/readers">
            <el-icon><User /></el-icon>
            <span>{{ t('layout.menu.readers') }}</span>
          </el-menu-item>
          <el-menu-item index="/fines">
            <el-icon><Money /></el-icon>
            <span>{{ t('layout.menu.fines') }}</span>
          </el-menu-item>
        </template>

        <template v-else>
          <el-menu-item index="/books">
            <el-icon><Reading /></el-icon>
            <span>{{ t('layout.menu.catalogue') }}</span>
          </el-menu-item>
          <el-menu-item index="/my-borrows">
            <el-icon><Tickets /></el-icon>
            <span>{{ t('layout.menu.myBorrows') }}</span>
          </el-menu-item>
          <el-menu-item index="/my-fines">
            <el-icon><Money /></el-icon>
            <span>{{ t('layout.menu.myFines') }}</span>
          </el-menu-item>
          <el-menu-item index="/profile">
            <el-icon><Avatar /></el-icon>
            <span>{{ t('layout.menu.myProfile') }}</span>
          </el-menu-item>
        </template>
      </el-menu>

      <div class="aside-foot">
        <span class="dot" />
        {{ t('layout.apiConnected', { role: roleLabel }) }}
      </div>
    </el-aside>

    <el-container class="app-body">
      <el-header class="app-header">
        <div class="header-title">
          <span class="header-eyebrow">
            {{ isStaff ? t('layout.staffWorkspace') : t('layout.readerPortal') }}
          </span>
          <strong>{{ pageTitle }}</strong>
        </div>

        <div class="header-actions">
          <LocaleSwitch />
          <el-dropdown trigger="click" @command="handleCommand">
            <span class="user-chip">
              <el-avatar :size="30" class="user-avatar">{{ initials(userStore.displayName) }}</el-avatar>
              <span class="user-meta">
                <span class="user-name">{{ userStore.displayName }}</span>
                <span class="user-role">{{ roleLabel }}</span>
              </span>
              <el-icon class="chevron"><SwitchButton /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="isReader" command="profile">
                  {{ t('layout.myProfile') }}
                </el-dropdown-item>
                <el-dropdown-item command="logout" divided>
                  {{ t('layout.signOut') }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="app-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
}

.app-aside {
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, #12211d 0%, #1b302a 100%);
  color: #ffffff;
  padding: 22px 14px;
  position: sticky;
  top: 0;
  height: 100vh;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 10px 22px;
  text-decoration: none;
  color: #ffffff;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: #d8b46a;
  color: #1b302a;
  font-weight: 700;
  font-size: 18px;
}

.brand-name {
  display: block;
  font-size: 15px;
  letter-spacing: 0.3px;
}

.brand-sub {
  display: block;
  font-size: 11px;
  color: #9db0aa;
  margin-top: 2px;
}

.app-menu {
  border-right: none;
  flex: 1;
}

.app-menu .el-menu-item {
  border-radius: 8px;
  margin-bottom: 4px;
  height: 46px;
  font-size: 13.5px;
}

.app-menu .el-menu-item:hover {
  background: rgba(255, 255, 255, 0.08) !important;
}

.app-menu .el-menu-item.is-active {
  background: rgba(216, 180, 106, 0.16) !important;
  box-shadow: inset 3px 0 0 #d8b46a;
}

.aside-foot {
  font-size: 11px;
  color: #8fa39d;
  padding: 12px 10px 0;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #5fbf8f;
  margin-right: 6px;
}

.app-body {
  min-width: 0;
}

.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: #ffffff;
  border-bottom: 1px solid var(--app-border);
  height: 68px;
  position: sticky;
  top: 0;
  z-index: 10;
}

.header-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.header-eyebrow {
  font-size: 10.5px;
  letter-spacing: 1.2px;
  text-transform: uppercase;
  color: var(--app-muted);
}

.header-title strong {
  font-size: 17px;
  font-weight: 600;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  padding: 6px 10px;
  border-radius: 10px;
  outline: none;
}

.user-chip:hover {
  background: var(--app-canvas);
}

.user-avatar {
  background: #2f5d50;
  font-size: 12px;
  font-weight: 600;
}

.user-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.user-name {
  font-size: 13px;
  font-weight: 600;
}

.user-role {
  font-size: 10.5px;
  color: var(--app-muted);
}

.chevron {
  color: #9aa7a2;
  font-size: 14px;
}

.app-main {
  background: var(--app-canvas);
  padding: 26px 28px 40px;
}

@media (max-width: 900px) {
  .app-aside {
    width: 76px !important;
    padding: 22px 8px;
  }

  .brand {
    justify-content: center;
    padding: 0 0 18px;
  }

  .brand-name,
  .brand-sub,
  .app-menu .el-menu-item span,
  .aside-foot {
    display: none;
  }

  .app-menu .el-menu-item {
    justify-content: center;
    padding: 0 !important;
  }
}
</style>
