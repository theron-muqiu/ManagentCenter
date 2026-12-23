import { request } from './http'

export interface RollTierView {
  tierKey: string
  tierLabel: string
  rollMin: number | null
  rollMax: number | null
  loaded: boolean
  totalCount: number
  sampleCount: number
  minExalted: number | null
  medianExalted: number | null
  minDivine: number | null
  medianDivine: number | null
  lastLoadedAt: string | null
}

export interface TabletModView {
  modKey: string
  name: string
  generationType: 'PREFIX' | 'SUFFIX' | string
  level: number
  weight: number
  family: string
  description: string
  officialStatId: string | null
  lowestRollPrice: RollTierView | null
  rollTiers: RollTierView[]
}

export interface TopValueModView {
  rank: number
  modKey: string
  name: string
  generationType: string
  description: string
  officialStatId: string | null
  lowestRollPrice: RollTierView | null
}

export interface TabletEntryView {
  code: string
  name: string
  slug: string
  sourceUrl: string
  implicitStatId: string
  implicitDesc: string
  defaultImplicitUsesMin: number
  topValueMods: TopValueModView[]
  prefixes: TabletModView[]
  suffixes: TabletModView[]
}

export interface RateSnapshot {
  source: string
  baseUnit: string
  fetchedAt: string
  cached: boolean
  ratesToExalted: Record<string, number>
}

export interface TabletMarketResponse {
  catalogSource: string
  catalogUpdatedAt: string
  unit: 'exalted' | 'divine'
  rates: RateSnapshot
  tablets: TabletEntryView[]
}

export function fetchTabletMarket(unit: 'exalted' | 'divine' = 'exalted', refreshCatalog = false): Promise<TabletMarketResponse> {
  return request<TabletMarketResponse>(`/poe2/tablets/prices?unit=${unit}&refreshCatalog=${refreshCatalog}`)
}

export function refreshCurrencyRates(): Promise<RateSnapshot> {
  return request<RateSnapshot>('/poe2/rates/refresh', 'POST')
}
