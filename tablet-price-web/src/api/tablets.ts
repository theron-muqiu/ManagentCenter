import type { TabletCatalog } from '../types/tablet'

interface ApiResponse<T> {
  code: number
  message?: string
  data: T
}

const API_BASE = (import.meta.env.VITE_API_BASE as string | undefined)?.replace(/\/$/, '') ?? ''

export async function fetchTabletMods(): Promise<TabletCatalog> {
  const res = await fetch(`${API_BASE}/api/base/tablets/mods`, {
    headers: { Accept: 'application/json' }
  })
  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`)
  }
  const json = (await res.json()) as ApiResponse<TabletCatalog>
  if (!json || !json.data) {
    throw new Error(json?.message || '返回数据为空')
  }
  return json.data
}
