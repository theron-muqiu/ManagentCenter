export type CurrencyUnit = 'DIVINE' | 'EXALTED' | 'CHAOS'
export type GenerationFilter = 'ALL' | 'PREFIX' | 'SUFFIX'
export type SortMode = 'FLOOR_DESC' | 'MEDIAN_DESC' | 'FLOOR_ASC'

export interface RollTierPrice {
  tierKey: string
  tierLabel: string
  rollMin: number | null
  rollMax: number | null
  sampleCount: number
  minExalted: number | null
  minChaos: number | null
  minDivine: number | null
  medianExalted: number | null
  medianChaos: number | null
  medianDivine: number | null
  updatedAt: string | null
}

export interface TabletModEntry {
  modKey: string
  name: string
  generationType: 'PREFIX' | 'SUFFIX' | string
  level: number
  weight: number
  family: string
  description: string
  officialStatId: string | null
  lowestRollPrice: RollTierPrice | null
  rollTiers: RollTierPrice[]
}

export interface TabletEntry {
  code: string
  name: string
  slug: string
  sourceUrl: string
  implicitStatId: string
  implicitDesc: string
  defaultImplicitUsesMin: number
  prefixes: TabletModEntry[]
  suffixes: TabletModEntry[]
}

export interface TabletCatalog {
  source: string
  updatedAt: string
  fromCache: boolean
  tablets: TabletEntry[]
}

export interface FlattenedModRow {
  rowId: string
  tabletCode: string
  tabletName: string
  modKey: string
  name: string
  description: string
  generationType: 'PREFIX' | 'SUFFIX' | string
  lowestRollPrice: RollTierPrice | null
  rollTiers: RollTierPrice[]
}
