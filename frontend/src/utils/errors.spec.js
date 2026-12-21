import { describe, expect, it } from 'vitest'

import i18n from '@/i18n'
import { ERROR_CODE_KEYS, createRequestError, localizedErrorMessage } from './errors'

describe('business error code mapping', () => {
  it('maps every documented API business code', () => {
    const codes = [40001, 40002, 40100, 40101, 40300, 40400, 40500, 40600, 40900, 41500, 42200, 42900, 50000]
    for (const code of codes) {
      expect(ERROR_CODE_KEYS[code], `code ${code}`).toBeTruthy()
    }
  })

  it('localizes a known business code', () => {
    i18n.global.locale.value = 'en'
    expect(localizedErrorMessage(40002)).toBe(
      'This action is not allowed by the current circulation rules.'
    )
    expect(localizedErrorMessage('40101')).toBe('Incorrect username or password.')

    i18n.global.locale.value = 'zh-CN'
    expect(localizedErrorMessage(40002)).toBe('当前借阅规则不允许此操作。')
    i18n.global.locale.value = 'en'
  })

  it('falls back to the server message or a generic request failure', () => {
    expect(localizedErrorMessage(99999, 'Server said no')).toBe('Server said no')
    expect(localizedErrorMessage(99999)).toBe('Request failed')
  })

  it('creates a RequestError carrying code, status and response data', () => {
    const response = { status: 409 }
    const error = createRequestError({
      message: 'conflict',
      code: 40900,
      status: 409,
      response,
      data: { field: 'isbn' },
      serverMessage: 'ISBN exists',
    })

    expect(error).toBeInstanceOf(Error)
    expect(error.name).toBe('RequestError')
    expect(error.message).toBe('conflict')
    expect(error.code).toBe(40900)
    expect(error.status).toBe(409)
    expect(error.response).toBe(response)
    expect(error.data).toEqual({ field: 'isbn' })
    expect(error.serverMessage).toBe('ISBN exists')
  })
})
