<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { fetchTabletMods } from './api/tablets'
import AffixDetailInspector from './components/AffixDetailInspector.vue'
import AffixTablePanel from './components/AffixTablePanel.vue'
import KpiStrip from './components/KpiStrip.vue'
import TopNavBar from './components/TopNavBar.vue'
import type {
  CurrencyUnit,
  FlattenedModRow,
  GenerationFilter,
  SortMode,
  TabletCatalog
} from './types/tablet'
import {
  formatPrice,
  formatShanghaiTime,
  getTierFloorPrice,
  getTierMedianPrice
} from './utils/format'

const DESIGN_WIDTH = 1440
const PAGE_SIZE = 9

const catalog = ref<TabletCatalog | null>(null)
const loading = ref(true)
const errorMsg = ref<string | null>(null)

const currency = ref<CurrencyUnit>('DIVINE')
const activeTabletCode = ref<string>('ALL')
const genFilter = ref<GenerationFilter>('ALL')
const minOneDivineOnly = ref(false)
const sortMode = ref<SortMode>('FLOOR_DESC')
const currentPage = ref(1)
const selectedRowId = ref<string | null>(null)

const scale = ref(1)
const canvasRef = ref<HTMLElement | null>(null)
const scaledHeight = ref<number | null>(null)

function updateScale() {
  const vw = window.innerWidth
  scale.value = vw < DESIGN_WIDTH ? vw / DESIGN_WIDTH : 1
  if (canvasRef.value) {
    scaledHeight.value = Math.ceil(canvasRef.value.offsetHeight * scale.value)
  }
}

async function loadData() {
  loading.value = true
  errorMsg.value = null
  try {
    catalog.value = await fetchTabletMods()
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : '数据加载失败'
  } finally {
    loading.value = false
    requestAnimationFrame(updateScale)
  }
}

onMounted(() => {
  loadData()
  updateScale()
  window.addEventListener('resize', updateScale)
})

onUnmounted(() => {
  window.removeEventListener('resize', updateScale)
})

const tabletTabs = computed(() => {
  const base = [{ code: 'ALL', name: '全部石板' }]
  if (!catalog.value) return base
  return [
    ...base,
    ...catalog.value.tablets.map((t) => ({ code: t.code, name: t.name }))
  ]
})

const allRows = computed<FlattenedModRow[]>(() => {
  if (!catalog.value) return []
  const list: FlattenedModRow[] = []
  for (const tablet of catalog.value.tablets) {
    for (const mod of [...tablet.prefixes, ...tablet.suffixes]) {
      list.push({
        rowId: `${tablet.code}:${mod.modKey}`,
        tabletCode: tablet.code,
        tabletName: tablet.name,
        modKey: mod.modKey,
        name: mod.name,
        description: mod.description,
        generationType: mod.generationType,
        lowestRollPrice: mod.lowestRollPrice,
        rollTiers: mod.rollTiers
      })
    }
  }
  return list
})

const filteredRows = computed(() => {
  let rows = allRows.value.filter((r) => r.lowestRollPrice !== null)

  if (activeTabletCode.value !== 'ALL') {
    rows = rows.filter((r) => r.tabletCode === activeTabletCode.value)
  }
  if (genFilter.value !== 'ALL') {
    rows = rows.filter((r) => r.generationType === genFilter.value)
  }
  if (minOneDivineOnly.value) {
    rows = rows.filter((r) => (r.lowestRollPrice?.minDivine ?? 0) >= 1)
  }

  const sorted = [...rows]
  sorted.sort((a, b) => {
    if (sortMode.value === 'MEDIAN_DESC') {
      const av = getTierMedianPrice(a.lowestRollPrice, currency.value) ?? -1
      const bv = getTierMedianPrice(b.lowestRollPrice, currency.value) ?? -1
      return bv - av
    }
    const av = getTierFloorPrice(a.lowestRollPrice, currency.value) ?? -1
    const bv = getTierFloorPrice(b.lowestRollPrice, currency.value) ?? -1
    return sortMode.value === 'FLOOR_ASC' ? av - bv : bv - av
  })
  return sorted
})

const pagedRows = computed(() => {
  const start = (currentPage.value - 1) * PAGE_SIZE
  return filteredRows.value.slice(start, start + PAGE_SIZE)
})

const selectedRow = computed(() => {
  if (filteredRows.value.length === 0) return null
  return (
    filteredRows.value.find((r) => r.rowId === selectedRowId.value) ??
    pagedRows.value[0] ??
    filteredRows.value[0]
  )
})

watch([activeTabletCode, genFilter, minOneDivineOnly, sortMode], () => {
  currentPage.value = 1
})

watch(
  pagedRows,
  (rows) => {
    if (rows.length > 0 && !rows.some((r) => r.rowId === selectedRowId.value)) {
      selectedRowId.value = rows[0].rowId
    }
    requestAnimationFrame(updateScale)
  },
  { immediate: true }
)

const kpiStats = computed(() => {
  const pricedRows = allRows.value.filter((r) => r.lowestRollPrice !== null)
  const tabletSet = new Set(pricedRows.map((r) => r.tabletCode))

  let maxRow: FlattenedModRow | null = null
  let maxVal = -1
  let totalTiers = 0
  let latestIso: string | null = catalog.value?.updatedAt ?? null

  for (const r of allRows.value) {
    for (const tier of r.rollTiers) {
      if (tier.minExalted !== null || tier.minDivine !== null) {
        totalTiers++
        if (tier.updatedAt && (!latestIso || tier.updatedAt > latestIso)) {
          latestIso = tier.updatedAt
        }
      }
    }
    const val = getTierFloorPrice(r.lowestRollPrice, currency.value)
    if (val !== null && val > maxVal) {
      maxVal = val
      maxRow = r
    }
  }

  const syncFmt = formatShanghaiTime(latestIso)
  return {
    totalMods: allRows.value.length,
    tabletTypeCount: catalog.value?.tablets.length ?? 0,
    highestPriceText: maxRow ? formatPrice(maxVal, currency.value) : '—',
    highestModSub: maxRow ? `${maxRow.name} · ${maxRow.tabletName}` : '暂无报价',
    totalTiers,
    pricedTabletCount: tabletSet.size,
    syncTimeText: syncFmt.time,
    syncDateText: syncFmt.date
  }
})

function cycleGenFilter() {
  if (genFilter.value === 'ALL') genFilter.value = 'PREFIX'
  else if (genFilter.value === 'PREFIX') genFilter.value = 'SUFFIX'
  else genFilter.value = 'ALL'
}

const genFilterLabel = computed(() => {
  if (genFilter.value === 'PREFIX') return '词缀位置：前缀'
  if (genFilter.value === 'SUFFIX') return '词缀位置：后缀'
  return '词缀位置：全部'
})

function cycleSortMode() {
  if (sortMode.value === 'FLOOR_DESC') sortMode.value = 'MEDIAN_DESC'
  else if (sortMode.value === 'MEDIAN_DESC') sortMode.value = 'FLOOR_ASC'
  else sortMode.value = 'FLOOR_DESC'
}

const sortModeLabel = computed(() => {
  if (sortMode.value === 'MEDIAN_DESC') return '排序：中位价由高到低'
  if (sortMode.value === 'FLOOR_ASC') return '排序：地板价由低到高'
  return '排序：地板价由高到低'
})
</script>

<template>
  <div
    class="viewport-shell"
    :style="scaledHeight ? { height: `${scaledHeight}px` } : undefined"
  >
    <div
      ref="canvasRef"
      class="design-canvas"
      :style="{
        transform: scale < 1 ? `scale(${scale})` : undefined,
        transformOrigin: 'top left'
      }"
    >
      <TopNavBar v-model:currency="currency" />

      <main class="main-container">
        <section class="header-block">
          <h1 class="page-heading">石板单词缀实时价格查询</h1>
          <p class="page-subtitle">
            面向玩家公开展示单条词缀石板的市集地板价、中位参考价与分档采样数，点击任意行可查看三档 Roll 价明细。
          </p>

          <div class="filter-bar">
            <div class="tablet-tabs" role="tablist" aria-label="石板类型筛选">
              <button
                v-for="tab in tabletTabs"
                :key="tab.code"
                type="button"
                role="tab"
                class="tab-btn"
                :class="{ active: activeTabletCode === tab.code }"
                :aria-selected="activeTabletCode === tab.code"
                @click="activeTabletCode = tab.code"
              >
                {{ tab.name }}
              </button>
            </div>

            <div class="secondary-filters">
              <button type="button" class="filter-chip" @click="cycleGenFilter">
                {{ genFilterLabel }}
              </button>
              <button
                type="button"
                class="filter-chip"
                :class="{ active: minOneDivineOnly }"
                @click="minOneDivineOnly = !minOneDivineOnly"
              >
                仅看 ≥ 1 D
              </button>
              <button type="button" class="filter-chip" @click="cycleSortMode">
                {{ sortModeLabel }}
              </button>
            </div>
          </div>
        </section>

        <div v-if="loading" class="status-banner">正在加载最新石板词缀价格数据...</div>
        <div v-else-if="errorMsg" class="status-banner error">
          <span>加载失败：{{ errorMsg }}</span>
          <button type="button" class="retry-btn" @click="loadData">重新加载</button>
        </div>

        <template v-else>
          <KpiStrip
            :total-mods="kpiStats.totalMods"
            :tablet-type-count="kpiStats.tabletTypeCount"
            :highest-price-text="kpiStats.highestPriceText"
            :highest-mod-sub="kpiStats.highestModSub"
            :total-tiers="kpiStats.totalTiers"
            :priced-tablet-count="kpiStats.pricedTabletCount"
            :sync-time-text="kpiStats.syncTimeText"
            :sync-date-text="kpiStats.syncDateText"
          />

          <div class="main-split">
            <AffixTablePanel
              :rows="pagedRows"
              :total-count="filteredRows.length"
              :current-page="currentPage"
              :page-size="PAGE_SIZE"
              :selected-row-id="selectedRow?.rowId ?? null"
              :currency="currency"
              :sort-mode="sortMode"
              @select="(r) => (selectedRowId = r.rowId)"
              @update:current-page="(p) => (currentPage = p)"
            />

            <AffixDetailInspector
              :selected="selectedRow"
              :currency="currency"
            />
          </div>
        </template>
      </main>
    </div>
  </div>
</template>

<style scoped>
.viewport-shell {
  width: 100%;
  display: flex;
  justify-content: center;
  overflow: hidden;
}

.design-canvas {
  width: 1440px;
  min-height: 100vh;
  background: var(--bg-canvas);
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}

.main-container {
  padding: 32px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.header-block {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.page-heading {
  font-size: 28px;
  font-weight: 600;
  line-height: 1.25;
  color: var(--text-primary);
}

.page-subtitle {
  font-size: 14px;
  color: var(--text-muted);
}

.filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.tablet-tabs {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tab-btn {
  height: 32px;
  padding: 0 12px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface-soft);
  border: 1px solid rgba(255, 255, 255, 0.1);
  font-size: 13px;
  color: var(--text-muted);
  transition: all 0.15s ease;
}

.tab-btn:hover {
  color: var(--text-primary);
}

.tab-btn.active {
  background: var(--accent-gold-bg);
  border-color: rgba(232, 194, 104, 0.55);
  color: var(--accent-gold);
  font-weight: 600;
}

.secondary-filters {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-chip {
  height: 32px;
  padding: 0 10px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface-soft);
  border: 1px solid rgba(255, 255, 255, 0.1);
  font-size: 12px;
  color: var(--text-secondary);
}

.filter-chip:hover {
  border-color: var(--border-strong);
}

.filter-chip.active {
  background: var(--accent-gold-bg);
  border-color: rgba(232, 194, 104, 0.55);
  color: var(--accent-gold);
}

.main-split {
  display: flex;
  align-items: flex-start;
  gap: 20px;
}

.status-banner {
  padding: 20px 24px;
  border-radius: var(--radius-card);
  background: var(--bg-table);
  border: 1px solid var(--border-default);
  font-size: 13px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.status-banner.error {
  border-color: rgba(224, 120, 102, 0.45);
  color: var(--semantic-red);
}

.retry-btn {
  height: 28px;
  padding: 0 12px;
  border-radius: var(--radius-md);
  background: rgba(224, 120, 102, 0.14);
  border: 1px solid rgba(224, 120, 102, 0.4);
  color: var(--semantic-red);
  font-size: 12px;
}
</style>
