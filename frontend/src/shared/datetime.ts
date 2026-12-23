/** 全站统一时间展示工具：默认按东八区输出 yyyy-MM-dd HH:mm:ss。 */

export const DISPLAY_TIME_ZONE = 'Asia/Shanghai'

const dateTimeFormatter = new Intl.DateTimeFormat('en-US', {
  timeZone: DISPLAY_TIME_ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
})

/** 将 ISO-8601 字符串、时间戳或 Date 统一格式化为 yyyy-MM-dd HH:mm:ss（Asia/Shanghai）。 */
export function formatDateTime(
  value: string | number | Date | null | undefined,
  fallback = '—',
): string {
  if (value === null || value === undefined || value === '') return fallback
  const date = value instanceof Date ? value : new Date(value)
  if (Number.isNaN(date.getTime())) return fallback
  const parts = Object.fromEntries(
    dateTimeFormatter.formatToParts(date).map(part => [part.type, part.value]),
  )
  return `${parts.year}-${parts.month}-${parts.day} ${parts.hour}:${parts.minute}:${parts.second}`
}
