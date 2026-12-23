import { formatDateTime } from '../../shared/datetime'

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

/** 展示时间，统一按东八区输出 yyyy-MM-dd HH:mm:ss。 */
export function formatTime(value: string | null): string {
  return formatDateTime(value)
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

/** 记账数据分区：导入入账后按分区失效刷新。 */
export type FinanceTopic = 'transactions' | 'accounts' | 'budgets' | 'dashboard'

/** 极简刷新总线：写操作完成后通知相关分区重新加载。 */
export function createRefreshBus() {
  const listeners = new Set<(topic: FinanceTopic) => void>()
  return {
    /** 订阅；返回取消订阅函数。 */
    on(listener: (topic: FinanceTopic) => void) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
    /** 通知若干分区失效。 */
    bump(...topics: FinanceTopic[]) {
      for (const topic of topics) for (const listener of [...listeners]) listener(topic)
    },
  }
}

/** 记账模块共用的刷新总线实例。 */
export const financeRefresh = createRefreshBus()

/**
 * 旧响应防回盖：同一分区多次加载时只允许最后一次结果生效。
 * 返回 pick() 取得当前请求序号，apply() 判断是否仍为最新。
 */
export function createLatestGuard() {
  let current = 0
  return {
    /** 开始一次加载，返回本次序号。 */
    pick() {
      current += 1
      return current
    },
    /** 该序号是否仍为最新（旧响应必须丢弃）。 */
    isLatest(token: number) {
      return token === current
    },
  }
}

/** 金额规则：正数、最多两位小数、整数部分不超过 12 位；与后端一致。 */
export function amountValid(value: string | number | null | undefined): boolean {
  if (value === null || value === undefined || value === '') return false
  const text = String(value).trim()
  return /^\d{1,12}(\.\d{1,2})?$/.test(text) && Number(text) > 0
}

/** 金额提示文案，与后端拒绝原因保持一致。 */
export const AMOUNT_RULE_HINT = '金额需大于 0，最多两位小数，整数部分不超过 12 位'
