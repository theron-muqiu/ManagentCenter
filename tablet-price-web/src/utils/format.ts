import type { CurrencyUnit, RollTierPrice } from '../types/tablet'

export function getUnitSuffix(unit: CurrencyUnit): string {
  if (unit === 'DIVINE') return 'D'
  if (unit === 'EXALTED') return 'E'
  return 'C'
}

export function getTierFloorPrice(tier: RollTierPrice | null | undefined, unit: CurrencyUnit): number | null {
  if (!tier) return null
  if (unit === 'DIVINE') return tier.minDivine
  if (unit === 'EXALTED') return tier.minExalted
  return tier.minChaos
}

export function getTierMedianPrice(tier: RollTierPrice | null | undefined, unit: CurrencyUnit): number | null {
  if (!tier) return null
  if (unit === 'DIVINE') return tier.medianDivine
  if (unit === 'EXALTED') return tier.medianExalted
  return tier.medianChaos
}

export function formatPrice(val: number | null | undefined, unit: CurrencyUnit): string {
  if (val === null || val === undefined || Number.isNaN(val)) return '—'
  const suffix = getUnitSuffix(unit)
  if (unit === 'DIVINE') {
    const fixed = val >= 10 ? val.toFixed(1) : val.toFixed(2)
    return `${fixed} ${suffix}`
  }
  const formatted = val >= 100
    ? Math.round(val).toLocaleString('en-US')
    : val.toFixed(1)
  return `${formatted} ${suffix}`
}

export function formatRollRange(tier: RollTierPrice): string {
  if (tier.rollMin === null && tier.rollMax === null) return tier.tierLabel
  if (tier.rollMin !== null && tier.rollMax !== null) {
    if (tier.rollMin === tier.rollMax) return `${tier.rollMin}`
    return `${tier.rollMin}–${tier.rollMax}`
  }
  return `${tier.rollMin ?? tier.rollMax}`
}

export function formatShanghaiTime(isoString: string | null | undefined): { time: string; date: string } {
  if (!isoString) return { time: '—', date: '尚未同步' }
  const d = new Date(isoString)
  if (Number.isNaN(d.getTime())) return { time: '—', date: '时间格式异常' }

  const parts = new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false
  }).formatToParts(d)

  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '00'
  return {
    time: `${get('hour')}:${get('minute')}:${get('second')}`,
    date: `${get('year')}-${get('month')}-${get('day')}`
  }
}
