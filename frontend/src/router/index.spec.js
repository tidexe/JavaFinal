import { ElMessage } from 'element-plus'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import { getMe } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import router, { authGuard } from './index'

vi.mock('@/api/auth', () => ({
  login: vi.fn(),
  getMe: vi.fn(),
}))

function route(overrides = {}) {
  return {
    meta: {},
    fullPath: '/books',
    name: 'books',
    ...overrides,
  }
}

describe('router guards', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
    i18n.global.locale.value = 'en'
    vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  })

  it('lets anonymous visitors open public pages', async () => {
    await expect(authGuard(route({ meta: { public: true }, fullPath: '/login' }))).resolves.toBe(
      true
    )
  })

  it('sends signed-in users away from login/register to their home', async () => {
    const store = useUserStore()
    store.token = 'token'
    store.user = { id: 1, username: 'reader2026', role: 'READER' }

    await expect(
      authGuard(route({ meta: { public: true }, fullPath: '/login' }))
    ).resolves.toEqual({ name: 'home' })
  })

  it('redirects anonymous visitors to login with the requested path', async () => {
    await expect(authGuard(route({ fullPath: '/circulation?tab=records' }))).resolves.toEqual({
      name: 'login',
      query: { redirect: '/circulation?tab=records' },
    })
  })

  it('allows a signed-in user with an allowed role', async () => {
    const store = useUserStore()
    store.token = 'token'
    store.user = { id: 2, username: 'librarian01', role: 'LIBRARIAN' }

    await expect(
      authGuard(route({ meta: { roles: ['LIBRARIAN', 'ADMIN'] }, fullPath: '/dashboard' }))
    ).resolves.toBe(true)
  })

  it('redirects a user lacking the required role and warns', async () => {
    const store = useUserStore()
    store.token = 'token'
    store.user = { id: 1, username: 'reader2026', role: 'READER' }

    await expect(
      authGuard(route({ meta: { roles: ['LIBRARIAN', 'ADMIN'] }, fullPath: '/dashboard' }))
    ).resolves.toEqual({ name: 'home' })
    expect(ElMessage.warning).toHaveBeenCalledWith('You do not have permission to open that page')
  })

  it('hydrates the user before checking roles', async () => {
    const store = useUserStore()
    store.token = 'token'
    store.user = null
    getMe.mockResolvedValue({
      id: 2,
      username: 'librarian01',
      role: 'LIBRARIAN',
      reader: null,
    })

    await expect(
      authGuard(route({ meta: { roles: ['LIBRARIAN', 'ADMIN'] }, fullPath: '/readers' }))
    ).resolves.toBe(true)
    expect(getMe).toHaveBeenCalledTimes(1)
    expect(store.role).toBe('LIBRARIAN')
  })

  it('logs out and redirects when the stored token can no longer fetch /me', async () => {
    const store = useUserStore()
    store.token = 'stale-token'
    store.user = null
    localStorage.setItem('library.token', 'stale-token')
    getMe.mockRejectedValue(new Error('401'))

    await expect(authGuard(route({ fullPath: '/dashboard' }))).resolves.toEqual({
      name: 'login',
      query: { redirect: '/dashboard' },
    })
    expect(store.token).toBeNull()
    expect(localStorage.getItem('library.token')).toBeNull()
  })

  it('registers the catch-all Not Found route and scroll behaviour', () => {
    const names = router.getRoutes().map((item) => item.name)
    expect(names).toContain('not-found')
    expect(router.options.scrollBehavior({}, {}, { left: 0, top: 120 })).toEqual({
      left: 0,
      top: 120,
    })
    expect(router.options.scrollBehavior({}, {}, null)).toEqual({ top: 0 })
  })
})
