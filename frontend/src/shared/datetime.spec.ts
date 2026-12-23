import { describe, expect, it } from 'vitest'
import { formatDateTime } from './datetime'

describe('全站统一时间格式化', () => {
  it('将 UTC ISO 时间按东八区格式化为 yyyy-MM-dd HH:mm:ss', () => {
    expect(formatDateTime('2026-12-22T08:24:18Z')).toBe('2026-12-22 16:24:18')
    expect(formatDateTime('2026-12-22T16:00:00Z')).toBe('2026-12-23 00:00:00')
  })

  it('兼容带偏移量的时间、Date 对象与时间戳', () => {
    expect(formatDateTime('2026-12-22T16:24:18+08:00')).toBe('2026-12-22 16:24:18')
    const timestamp = Date.UTC(2026, 0, 1, 0, 5, 9)
    expect(formatDateTime(timestamp)).toBe('2026-01-01 08:05:09')
    expect(formatDateTime(new Date(timestamp))).toBe('2026-01-01 08:05:09')
  })

  it('空值与非法时间返回兜底文本', () => {
    expect(formatDateTime(null)).toBe('—')
    expect(formatDateTime(undefined)).toBe('—')
    expect(formatDateTime('')).toBe('—')
    expect(formatDateTime('invalid-date', '-')).toBe('-')
  })
})
