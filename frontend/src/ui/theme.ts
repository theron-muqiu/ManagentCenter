/** 全站主题：语义 token 已就绪，这里只负责切换与持久化。 */

/** 主题模式。 */
export type ThemeMode = 'light' | 'dark'

/** 存储键：仅保存模式，不含任何个人信息。 */
const STORAGE_KEY = 'mc-theme'

/** 读取已保存主题；无记录或非法值时默认启用冷色调暗夜指挥台（dark）。 */
export function readStoredTheme(): ThemeMode {
  try {
    const value = localStorage.getItem(STORAGE_KEY)
    return value === 'light' ? 'light' : 'dark'
  } catch {
    return 'dark'
  }
}

/** 应用主题：只切换 html.dark，不触碰组件 DOM。 */
export function applyTheme(mode: ThemeMode): void {
  const root = document.documentElement
  root.classList.toggle('dark', mode === 'dark')
  root.dataset.theme = mode
}

/** 切换并持久化；返回生效后的模式。 */
export function setTheme(mode: ThemeMode): ThemeMode {
  applyTheme(mode)
  try {
    localStorage.setItem(STORAGE_KEY, mode)
  } catch {
    // 存储不可用时仍应用本次主题，不阻塞使用。
  }
  return mode
}

/** 在挂载前调用，避免首屏闪烁。 */
export function bootstrapTheme(): ThemeMode {
  const mode = readStoredTheme()
  applyTheme(mode)
  return mode
}
