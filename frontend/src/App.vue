<script setup>
import { computed, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import en from 'element-plus/es/locale/lang/en'
import zhCn from 'element-plus/es/locale/lang/zh-cn'

const route = useRoute()
const { locale, t } = useI18n({ useScope: 'global' })

const elementLocale = computed(() => (locale.value === 'zh-CN' ? zhCn : en))

function updateTitle() {
  const pageTitle = route.meta.title ? t(route.meta.title) : ''
  document.title = pageTitle ? `${pageTitle} · ${t('common.appTitle')}` : t('common.appTitle')
}

watch([() => route.meta.title, locale], updateTitle, { immediate: true })
</script>

<template>
  <el-config-provider :locale="elementLocale">
    <router-view />
  </el-config-provider>
</template>
