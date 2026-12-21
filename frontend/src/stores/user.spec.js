import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import { getMe, login as loginApi } from '@/api/auth'
import { useUserStore } from './user'

vi.mock('@/api/auth', () => ({
  login: vi.fn(),
  getMe: vi.fn(),
}))

describe('user store', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
    i18n.global.locale.value = 'en'
  })

  it('logs in, stores the session and exposes staff getters', async () => {
    loginApi.mockResolvedValue({
      token: 'jwt-1',
      user: { id: 2, username: 'librarian01', role: 'LIBRARIAN' },
    })
    const store = useUserStore()

    const result = await store.login({ username: 'librarian01', password: 'secret' })

    expect(result.token).toBe('jwt-1')
    expect(store.token).toBe('jwt-1')
    expect(store.user).toEqual({ id: 2, username: 'librarian01', role: 'LIBRARIAN' })
    expect(store.reader).toBeNull()
    expect(store.isAuthenticated).toBe(true)
    expect(store.isStaff).toBe(true)
    expect(store.isAdmin).toBe(false)
    expect(store.role).toBe('LIBRARIAN')
    expect(store.homeRoute).toBe('/dashboard')
    expect(store.displayName).toBe('librarian01')
    expect(localStorage.getItem('library.token')).toBe('jwt-1')
    expect(JSON.parse(localStorage.getItem('library.user')).username).toBe('librarian01')
  })

  it('hydrates the session from localStorage', () => {
    localStorage.setItem('library.token', 'saved-token')
    localStorage.setItem('library.user', JSON.stringify({ id: 3, username: 'admin01', role: 'ADMIN' }))
    const store = useUserStore()

    expect(store.token).toBe('saved-token')
    expect(store.isAuthenticated).toBe(true)
    expect(store.isStaff).toBe(true)
    expect(store.isAdmin).toBe(true)
    expect(store.homeRoute).toBe('/dashboard')
  })

  it('fetches the current profile and prefers the reader name', async () => {
    localStorage.setItem('library.token', 'reader-token')
    const store = useUserStore()
    getMe.mockResolvedValue({
      id: 4,
      username: 'reader2026',
      role: 'READER',
      reader: { id: 1, cardNo: 'R202600001', name: 'Zhang San', status: 1 },
    })

    await store.fetchMe()

    expect(store.user).toEqual({ id: 4, username: 'reader2026', role: 'READER' })
    expect(store.reader.name).toBe('Zhang San')
    expect(store.displayName).toBe('Zhang San')
    expect(store.isStaff).toBe(false)
    expect(store.homeRoute).toBe('/books')
    expect(JSON.parse(localStorage.getItem('library.user')).role).toBe('READER')
  })

  it('falls back to the localized guest label without a user', () => {
    const store = useUserStore()
    expect(store.isAuthenticated).toBe(false)
    expect(store.displayName).toBe('Guest')
    expect(store.homeRoute).toBe('/books')
  })

  it('logout clears state and storage', async () => {
    localStorage.setItem('library.token', 'jwt-2')
    localStorage.setItem('library.user', JSON.stringify({ id: 2, username: 'librarian01', role: 'LIBRARIAN' }))
    const store = useUserStore()
    store.reader = { name: 'Reader' }

    store.logout()

    expect(store.token).toBeNull()
    expect(store.user).toBeNull()
    expect(store.reader).toBeNull()
    expect(store.isAuthenticated).toBe(false)
    expect(localStorage.getItem('library.token')).toBeNull()
    expect(localStorage.getItem('library.user')).toBeNull()
  })
})
