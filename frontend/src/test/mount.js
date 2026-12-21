import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'

import i18n from '@/i18n'

export function mountWithPlugins(component, options = {}) {
  const { plugins: extraPlugins = [], stubs: extraStubs = {}, ...globalOptions } =
    options.global || {}

  return mount(component, {
    ...options,
    global: {
      ...globalOptions,
      plugins: [ElementPlus, i18n, ...extraPlugins],
      stubs: {
        teleport: { template: '<div><slot /></div>' },
        ...extraStubs,
      },
    },
  })
}
