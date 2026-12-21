import { beforeEach, describe, expect, it } from 'vitest'

import { clearAuth, getStoredUser, getToken, setAuth, setStoredUser } from './auth'

describe('auth storage', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('stores and clears the token and user', () => {
    setAuth('jwt-token', { id: 2, username: 'librarian01', role: 'LIBRARIAN' })

    expect(getToken()).toBe('jwt-token')
    expect(getStoredUser()).toEqual({ id: 2, username: 'librarian01', role: 'LIBRARIAN' })

    clearAuth()
    expect(getToken()).toBeNull()
    expect(getStoredUser()).toBeNull()
  })

  it('returns null for corrupt stored user JSON', () => {
    localStorage.setItem('library.user', '{not json')
    expect(getStoredUser()).toBeNull()
  })

  it('updates only the stored user', () => {
    setStoredUser({ id: 1, username: 'reader2026', role: 'READER' })
    expect(getStoredUser().username).toBe('reader2026')
    expect(getToken()).toBeNull()
  })
})
