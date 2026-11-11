/** 记账模块前端共用的格式化与辅助函数。 */

/** 当前月份 YYYY-MM（浏览器本地时区，与账本时区一致时可直接使用）。 */
export function currentMonth(): string {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

/** 把本地时间格式化为 UTC ISO 8601 字符串，供后端解析。 */
export function toIso(value: Date | string | null): string {
  if (!value) return ''
  const date = typeof value === 'string' ? new Date(value) : value
  return date.toISOString()
}

/** 展示时间，按本地时区。 */
export function formatTime(value: string | null): string {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

/** 展示日期。 */
export function formatDate(value: string | null): string {
  if (!value) return '—'
  return new Date(value).toLocaleDateString('zh-CN')
}

/** 金额展示，统一两位小数。 */
export function formatAmount(value: string | null | undefined): string {
  if (value === null || value === undefined || value === '') return '0.00'
  return Number(value).toFixed(2)
}

/** 统一提取后端错误文案。 */
export function errorText(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后再试'
}

/** 生成幂等标识。 */
export function newRequestId(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) return crypto.randomUUID()
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}
