import { describe, expect, it } from 'vitest'

import { cleanParams } from './params'

describe('cleanParams', () => {
  it('drops null, undefined and empty-string values', () => {
    expect(
      cleanParams({
        keyword: 'clean',
        page: 1,
        status: '',
        categoryId: null,
        readerId: undefined,
        available: false,
        sort: 'createdAt,desc',
      })
    ).toEqual({
      keyword: 'clean',
      page: 1,
      available: false,
      sort: 'createdAt,desc',
    })
  })

  it('keeps zero and false, and handles an empty call', () => {
    expect(cleanParams({ status: 0, available: false })).toEqual({ status: 0, available: false })
    expect(cleanParams()).toEqual({})
  })
})
