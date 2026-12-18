<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { Check, Switch } from '@element-plus/icons-vue'

import { setLocale, SUPPORTED_LOCALES } from '@/i18n'

const { locale, t } = useI18n()

const current = computed(
  () => SUPPORTED_LOCALES.find((item) => item.value === locale.value) || SUPPORTED_LOCALES[0]
)

function handleLocale(value) {
  setLocale(value)
}
</script>

<template>
  <el-dropdown trigger="click" @command="handleLocale">
    <el-button text size="small" class="locale-trigger" :aria-label="t('common.language')">
      <el-icon><Switch /></el-icon>
      <span>{{ current.short }}</span>
    </el-button>
    <template #dropdown>
      <el-dropdown-menu>
        <el-dropdown-item v-for="item in SUPPORTED_LOCALES" :key="item.value" :command="item.value">
          <span class="locale-option">
            <el-icon v-if="item.value === locale"><Check /></el-icon>
            <span v-else class="locale-spacer" />
            <span>{{ item.label }}</span>
          </span>
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style scoped>
.locale-trigger {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: inherit;
  font-size: 12px;
  padding: 4px 8px;
}

.locale-option {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.locale-spacer {
  display: inline-block;
  width: 1em;
}
</style>
