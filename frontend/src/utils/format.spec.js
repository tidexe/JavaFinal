import { afterEach, describe, expect, it, vi } from 'vitest'

import {
  borrowStatusType,
  daysAgoString,
  fineStatusType,
  formatDate,
  formatDateTime,
  formatMoney,
  initials,
  todayString,
} from './format'

describe('format utilities', () => {
  it('formats dates and datetimes', () => {
    expect(formatDate('2026-12-08T14:30:00')).toBe('2026-12-08')
    expect(formatDate(null)).toBe('—')
    expect(formatDate('')).toBe('—')
    expect(formatDateTime('2026-12-08T14:30:45')).toBe('2026-12-08 14:30')
    expect(formatDateTime(undefined)).toBe('—')
  })

  it('formats money with two decimals', () => {
    expect(formatMoney(2.5)).toBe('2.50')
    expect(formatMoney('12')).toBe('12.00')
    expect(formatMoney(null)).toBe('0.00')
    expect(formatMoney(undefined)).toBe('0.00')
  })

  it('derives initials from one or two names', () => {
    expect(initials('Clean Code')).toBe('CC')
    expect(initials('张 三')).toBe('张三')
    expect(initials('Zhang San Feng')).toBe('ZF')
    expect(initials('reader')).toBe('RE')
    expect(initials('')).toBe('?')
    expect(initials(null)).toBe('?')
  })

  it('maps borrow and fine statuses to tag types', () => {
    expect(borrowStatusType('BORROWED')).toBe('primary')
    expect(borrowStatusType('OVERDUE')).toBe('danger')
    expect(borrowStatusType('RETURNED')).toBe('info')
    expect(borrowStatusType('UNKNOWN')).toBe('info')
    expect(fineStatusType('UNPAID')).toBe('danger')
    expect(fineStatusType('PAID')).toBe('success')
    expect(fineStatusType('WAIVED')).toBe('info')
    expect(fineStatusType('UNKNOWN')).toBe('info')
  })

  it('computes today and past dates from a fixed clock', () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date(2026, 11, 18, 9, 30))
    expect(todayString()).toBe('2026-12-18')
    expect(daysAgoString(29)).toBe('2026-11-19')
    expect(daysAgoString(0)).toBe('2026-12-18')
  })

  afterEach(() => {
    vi.useRealTimers()
  })
})
