<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton } from 'element-plus'
import { DataAnalysis, List, Plus } from '@element-plus/icons-vue'
import SpendingStatsSection from './SpendingStatsSection.vue'
import BillDetailsSection from './BillDetailsSection.vue'

/** 个人账单两分区：花销统计（默认）、账单明细。 */
const SECTIONS = ['stats', 'details'] as const
type Section = typeof SECTIONS[number]

const NAV_ITEMS: { key: Section; label: string; icon: typeof DataAnalysis }[] = [
  { key: 'stats', label: '花销统计', icon: DataAnalysis },
  { key: 'details', label: '账单明细', icon: List },
]

const LEGACY_MAP: Record<string, Section> = {
  dashboard: 'stats',
  reports: 'stats',
  imports: 'stats',
  transactions: 'details',
  recycle: 'details',
  categories: 'details',
  budgets: 'stats',
  accounts: 'details',
}

const route = useRoute()
const router = useRouter()

function fromQuery(): Section {
  const value = typeof route.query.section === 'string' ? route.query.section : ''
  if ((SECTIONS as readonly string[]).includes(value)) return value as Section
  if (value in LEGACY_MAP) return LEGACY_MAP[value]
  return 'stats'
}

const tab = ref<Section>(fromQuery())

onMounted(() => {
  if (route.query.section !== undefined && route.query.section !== tab.value) {
    void router.replace({ query: { ...route.query, section: tab.value } })
  }
})

watch(tab, value => {
  if (route.query.section === value) return
  void router.replace({ query: { ...route.query, section: value } })
})

const detailsFilter = ref<{ month?: string; from?: string; to?: string; categoryId?: string; accountId?: string; nonce: number } | null>(null)
const openRecordNonce = ref(0)

function goDetails(filter?: { month?: string; from?: string; to?: string; categoryId?: string; accountId?: string }) {
  tab.value = 'details'
  if (filter) {
    detailsFilter.value = { ...filter, nonce: Date.now() }
  }
}

function goQuickRecord() {
  tab.value = 'details'
  window.setTimeout(() => {
    openRecordNonce.value += 1
  }, 0)
}
</script>

<template>
  <div class="finance-page">
    <header class="finance-hero-bar">
      <div class="finance-hero-bar__title">
        <div class="finance-hero-bar__badge">
          <DataAnalysis aria-hidden="true" />
        </div>
        <div>
          <h1>个人花销与账单</h1>
          <p class="muted">多钱包与多支付渠道人工记账、二次类型目录与收支统计中心</p>
        </div>
      </div>

      <nav class="finance-segmented" aria-label="记账工作区切换">
        <button
          v-for="item in NAV_ITEMS"
          :key="item.key"
          type="button"
          class="finance-segmented__item"
          :class="{ 'is-active': tab === item.key }"
          @click="tab = item.key"
        >
          <component :is="item.icon" class="finance-segmented__icon" aria-hidden="true" />
          <span>{{ item.label }}</span>
        </button>
      </nav>

      <div class="finance-hero-bar__actions">
        <el-button type="primary" :icon="Plus" @click="goQuickRecord">记一笔</el-button>
      </div>
    </header>

    <main class="finance-stage">
      <SpendingStatsSection
        v-if="tab === 'stats'"
        @go-details="goDetails"
      />
      <BillDetailsSection
        v-if="tab === 'details'"
        :external-filter="detailsFilter"
        :open-record-nonce="openRecordNonce"
      />
    </main>
  </div>
</template>

<style scoped>
.finance-hero-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 22px;
  background: var(--mc-bg-surface);
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-lg);
  box-shadow: var(--mc-shadow-sm);
}
.finance-hero-bar__title {
  display: flex;
  align-items: center;
  gap: 14px;
}
.finance-hero-bar__title h1 {
  margin: 0 0 2px;
  font-size: 20px;
  font-weight: 700;
  color: var(--mc-text-primary);
}
.finance-hero-bar__badge {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: var(--mc-accent-weak);
  color: var(--mc-accent);
  flex-shrink: 0;
}
.finance-hero-bar__badge svg {
  width: 22px;
  height: 22px;
}
.finance-segmented {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  background: var(--mc-bg-subtle);
  border: 1px solid var(--mc-border);
  border-radius: 12px;
}
.finance-segmented__item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 16px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--mc-text-muted);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}
.finance-segmented__item:hover {
  color: var(--mc-text-primary);
}
.finance-segmented__item.is-active {
  background: var(--mc-bg-surface);
  color: var(--mc-accent);
  font-weight: 600;
  box-shadow: var(--mc-shadow-sm);
}
.finance-segmented__icon {
  width: 16px;
  height: 16px;
}
.finance-hero-bar__actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
.finance-stage {
  display: flex;
  flex-direction: column;
  gap: 18px;
}
</style>
