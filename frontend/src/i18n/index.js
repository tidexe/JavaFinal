import { createI18n } from 'vue-i18n'

import en from './locales/en'
import zhCN from './locales/zh-CN'

export const SUPPORTED_LOCALES = [
  { value: 'en', label: 'English', short: 'EN' },
  { value: 'zh-CN', label: '简体中文', short: '中' },
]

const STORAGE_KEY = 'library.locale'
const FALLBACK_LOCALE = 'en'

function resolveInitialLocale() {
  const stored = localStorage.getItem(STORAGE_KEY)
  if (SUPPORTED_LOCALES.some((item) => item.value === stored)) {
    return stored
  }
  const browserLocale = navigator.language || ''
  if (browserLocale.toLowerCase().startsWith('zh')) {
    return 'zh-CN'
  }
  return FALLBACK_LOCALE
}

const i18n = createI18n({
  legacy: false,
  globalInjection: true,
  locale: resolveInitialLocale(),
  fallbackLocale: FALLBACK_LOCALE,
  messages: {
    en,
    'zh-CN': zhCN,
  },
})

export function setLocale(locale) {
  if (!SUPPORTED_LOCALES.some((item) => item.value === locale)) return
  i18n.global.locale.value = locale
  localStorage.setItem(STORAGE_KEY, locale)
  document.documentElement.lang = locale
}

export function translate(key, ...args) {
  return i18n.global.t(key, ...args)
}

document.documentElement.lang = i18n.global.locale.value

export default i18n
