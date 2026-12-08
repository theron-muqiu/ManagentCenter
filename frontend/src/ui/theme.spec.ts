import { beforeEach, describe, expect, it } from 'vitest'
import { applyTheme, bootstrapTheme, readStoredTheme, setTheme } from './theme'

beforeEach(() => {
  localStorage.clear()
  document.documentElement.classList.remove('dark')
  delete document.documentElement.dataset.theme
})

describe('主题切换', () => {
  it('默认冷调暗夜：无记录或非法值都回落到 dark', () => {
    expect(readStoredTheme()).toBe('dark')
    localStorage.setItem('mc-theme', 'neon')
    expect(readStoredTheme()).toBe('dark')
  })

  it('切换只改 html.dark 与 data-theme，并持久化', () => {
    expect(setTheme('dark')).toBe('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(localStorage.getItem('mc-theme')).toBe('dark')

    setTheme('light')
    expect(document.documentElement.classList.contains('dark')).toBe(false)
    expect(document.documentElement.dataset.theme).toBe('light')
  })

  it('启动时应用已保存主题，避免首屏闪烁', () => {
    localStorage.setItem('mc-theme', 'dark')
    expect(bootstrapTheme()).toBe('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)
  })

  it('存储不可用时不抛错，本次主题仍生效', () => {
    const original = Storage.prototype.setItem
    Storage.prototype.setItem = () => { throw new Error('denied') }
    try {
      expect(() => applyTheme('dark')).not.toThrow()
      expect(setTheme('dark')).toBe('dark')
      expect(document.documentElement.classList.contains('dark')).toBe(true)
    } finally {
      Storage.prototype.setItem = original
    }
  })
})
