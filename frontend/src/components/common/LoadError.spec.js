import { createMemoryHistory, createRouter } from 'vue-router'
import { describe, expect, it } from 'vitest'

import NotFoundView from '@/views/NotFoundView.vue'
import LoadError from './LoadError.vue'
import { mountWithPlugins } from '@/test/mount'

describe('LoadError', () => {
  it('shows a localized error with a retry button', async () => {
    const wrapper = mountWithPlugins(LoadError)

    expect(wrapper.text()).toContain('Could not load this data')
    expect(wrapper.text()).toContain('Check your connection and try again.')

    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('retry')).toHaveLength(1)
  })

  it('accepts a custom title', () => {
    const wrapper = mountWithPlugins(LoadError, { props: { title: 'Dashboard unavailable' } })
    expect(wrapper.text()).toContain('Dashboard unavailable')
  })
})

describe('NotFoundView', () => {
  it('navigates home from the not found page', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: { template: '<div>home</div>' } },
        { path: '/missing', component: NotFoundView },
      ],
    })
    await router.push('/missing')
    await router.isReady()

    const wrapper = mountWithPlugins(NotFoundView, { global: { plugins: [router] } })
    expect(wrapper.text()).toContain('Page not found')

    await wrapper.find('button').trigger('click')
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(router.currentRoute.value.path).toBe('/')
  })
})
