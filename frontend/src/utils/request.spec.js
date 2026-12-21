import { AxiosError } from 'axios'
import { ElMessage } from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import { clearAuth, getToken, setAuth } from './auth'
import { redirectToLogin } from './navigation'
import request from './request'

vi.mock('element-plus', () => ({
  ElMessage: {
    error: vi.fn(),
    success: vi.fn(),
    warning: vi.fn(),
  },
}))

vi.mock('./navigation', () => ({
  redirectToLogin: vi.fn(),
}))

function envelopeAdapter(body, status = 200) {
  return async (config) => ({
    data: body,
    status,
    statusText: 'OK',
    headers: {},
    config,
  })
}

function errorAdapter(body, status) {
  return async (config) => {
    const response = { data: body, status, statusText: 'Error', headers: {}, config }
    throw new AxiosError('Request failed', 'ERR_BAD_REQUEST', config, null, response)
  }
}

describe('Axios request wrapper', () => {
  beforeEach(() => {
    localStorage.clear()
    i18n.global.locale.value = 'en'
  })

  it('attaches the bearer token from storage', async () => {
    setAuth('stored-token', { id: 2, username: 'librarian01', role: 'LIBRARIAN' })
    const adapter = vi.fn(envelopeAdapter({ code: 0, message: 'OK', data: { ok: true } }))

    const data = await request.get('/books', { adapter })

    expect(data).toEqual({ ok: true })
    expect(adapter.mock.calls[0][0].headers.Authorization).toBe('Bearer stored-token')
  })

  it('omits the Authorization header without a token', async () => {
    const adapter = vi.fn(envelopeAdapter({ code: 0, message: 'OK', data: [] }))

    await request.get('/books', { adapter })

    expect(adapter.mock.calls[0][0].headers.Authorization).toBeUndefined()
  })

  it('rejects a business error returned with HTTP 200 and keeps code/data', async () => {
    const adapter = envelopeAdapter(
      { code: 40002, message: 'Borrow quota exceeded', data: { field: 'quota' } },
      200
    )

    await expect(request.post('/borrows', {}, { adapter })).rejects.toMatchObject({
      name: 'RequestError',
      code: 40002,
      status: 200,
      data: { field: 'quota' },
      serverMessage: 'Borrow quota exceeded',
      message: 'This action is not allowed by the current circulation rules.',
    })
    expect(ElMessage.error).toHaveBeenCalledWith(
      'This action is not allowed by the current circulation rules.'
    )
  })

  it('localizes HTTP errors using the business code and preserves the status', async () => {
    i18n.global.locale.value = 'zh-CN'
    const adapter = errorAdapter({ code: 40900, message: 'Conflict', data: null }, 409)

    await expect(request.delete('/books/101', { adapter })).rejects.toMatchObject({
      name: 'RequestError',
      code: 40900,
      status: 409,
      message: '该操作与现有数据冲突。',
    })
    expect(ElMessage.error).toHaveBeenCalledWith('该操作与现有数据冲突。')
  })

  it('falls back to the server message for an unmapped error code', async () => {
    const adapter = errorAdapter({ code: 59999, message: 'Custom server error' }, 500)

    await expect(request.get('/books', { adapter })).rejects.toMatchObject({
      code: 59999,
      status: 500,
      message: 'Custom server error',
    })
  })

  it('treats a missing response as a network error', async () => {
    const adapter = async () => {
      throw new Error('Network Error')
    }

    await expect(request.get('/books', { adapter })).rejects.toMatchObject({
      code: null,
      status: null,
      message: 'Network error — is the backend running?',
    })
  })

  it('clears the session and redirects on 40100', async () => {
    setAuth('expired-token', { id: 1, username: 'reader2026', role: 'READER' })
    localStorage.setItem('library.token', 'expired-token')
    const adapter = errorAdapter({ code: 40100, message: 'Unauthorized', data: null }, 401)

    await expect(request.get('/auth/me', { adapter })).rejects.toMatchObject({
      code: 40100,
      status: 401,
      message: 'Session expired, please sign in again',
    })
    expect(getToken()).toBeNull()
    expect(localStorage.getItem('library.user')).toBeNull()
    expect(redirectToLogin).toHaveBeenCalledTimes(1)
    expect(ElMessage.error).toHaveBeenCalledWith('Session expired, please sign in again')
    clearAuth()
  })

  it('passes through payloads that are not wrapped in the envelope', async () => {
    const adapter = envelopeAdapter('plain-text')

    await expect(request.get('/custom', { adapter })).resolves.toBe('plain-text')
  })
})
