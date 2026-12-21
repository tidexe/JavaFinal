import { describe, expect, it } from 'vitest'

import en from './locales/en'
import zhCN from './locales/zh-CN'

function flatten(value, prefix = '') {
  return Object.entries(value).reduce((keys, [key, child]) => {
    const path = prefix ? `${prefix}.${key}` : key
    if (child && typeof child === 'object' && !Array.isArray(child)) {
      return keys.concat(flatten(child, path))
    }
    return keys.concat(path)
  }, [])
}

describe('locale bundles', () => {
  it('define the same translation keys', () => {
    const englishKeys = flatten(en).sort()
    const chineseKeys = flatten(zhCN).sort()
    expect(chineseKeys).toEqual(englishKeys)
  })

  it('have non-empty strings for every key', () => {
    for (const bundle of [en, zhCN]) {
      const entries = []
      const walk = (value, prefix = '') => {
        for (const [key, child] of Object.entries(value)) {
          const path = prefix ? `${prefix}.${key}` : key
          if (child && typeof child === 'object') {
            walk(child, path)
          } else {
            entries.push([path, child])
          }
        }
      }
      walk(bundle)
      for (const [path, message] of entries) {
        expect(typeof message, path).toBe('string')
        expect(message.trim().length, path).toBeGreaterThan(0)
      }
    }
  })
})
