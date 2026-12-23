<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  ElAlert, ElButton, ElCard, ElEmpty, ElInput, ElMessage,
  ElOption, ElRadioButton, ElRadioGroup, ElSelect,
  ElTabPane, ElTable, ElTableColumn, ElTabs, ElTag,
} from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { fetchTabletMarket, refreshCurrencyRates, type RollTierView, type TabletEntryView, type TabletMarketResponse, type TabletModView } from '../../api/poe2'
import { useAuth } from '../../stores/auth'
import { formatDateTime } from '../../shared/datetime'

const auth = useAuth()
const loading = ref(false)
const refreshingRates = ref(false)
const refreshingCatalog = ref(false)
const errorMsg = ref('')

const market = ref<TabletMarketResponse | null>(null)
const selectedCode = ref('breach')
const unit = ref<'exalted' | 'divine'>('exalted')
const activeTab = ref<'list' | 'top10'>('list')
const affixFilter = ref<'ALL' | 'PREFIX' | 'SUFFIX'>('ALL')
const keyword = ref('')

const canRefreshRates = computed(() => auth.can('poe2:rate:refresh'))

const activeTablet = computed<TabletEntryView | null>(() => {
  if (!market.value?.tablets?.length) return null
  return market.value.tablets.find(t => t.code === selectedCode.value) ?? market.value.tablets[0]
})

const divineRate = computed(() => market.value?.rates?.ratesToExalted?.divine ?? null)
const chaosRate = computed(() => market.value?.rates?.ratesToExalted?.chaos ?? null)

function filterMods(mods: TabletModView[]): TabletModView[] {
  const q = keyword.value.trim().toLowerCase()
  if (!q) return mods
  return mods.filter(m =>
    m.name.toLowerCase().includes(q)
    || m.description.toLowerCase().includes(q)
    || m.family.toLowerCase().includes(q))
}

const filteredMods = computed<TabletModView[]>(() => {
  if (!activeTablet.value) return []
  const list: TabletModView[] = []
  if (affixFilter.value === 'ALL' || affixFilter.value === 'PREFIX') {
    list.push(...filterMods(activeTablet.value.prefixes))
  }
  if (affixFilter.value === 'ALL' || affixFilter.value === 'SUFFIX') {
    list.push(...filterMods(activeTablet.value.suffixes))
  }
  return list
})

function formatPrice(tier: RollTierView | null | undefined, kind: 'min' | 'median'): string {
  if (!tier || !tier.loaded || tier.totalCount <= 0) return '-'
  const val = unit.value === 'divine'
    ? (kind === 'min' ? tier.minDivine : tier.medianDivine)
    : (kind === 'min' ? tier.minExalted : tier.medianExalted)
  if (val === null || val === undefined) return '-'
  return `${val} ${unit.value === 'divine' ? 'D' : 'E'}`
}

function tierStatusText(tier: RollTierView): string {
  if (!tier.loaded) return '未加载'
  if (tier.totalCount <= 0) return '暂无在售'
  return `已加载 (${tier.sampleCount})`
}

function tierStatusType(tier: RollTierView): 'success' | 'info' | 'warning' {
  if (!tier.loaded) return 'info'
  if (tier.totalCount <= 0) return 'warning'
  return 'success'
}

function formatRollRange(tier: RollTierView): string {
  if (tier.rollMin === null || tier.rollMax === null) return '-'
  if (tier.rollMin === tier.rollMax) return String(tier.rollMin)
  return `${tier.rollMin} - ${tier.rollMax}`
}

async function loadMarket(forceCatalog = false) {
  loading.value = true
  errorMsg.value = ''
  try {
    market.value = await fetchTabletMarket(unit.value, forceCatalog)
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '加载石板价格失败'
  } finally {
    loading.value = false
    refreshingCatalog.value = false
  }
}

async function handleRefreshRates() {
  refreshingRates.value = true
  try {
    await refreshCurrencyRates()
    ElMessage.success('已刷新通货汇率并重算石板价格')
    await loadMarket(false)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '刷新汇率失败')
  } finally {
    refreshingRates.value = false
  }
}

async function handleRefreshCatalog() {
  refreshingCatalog.value = true
  await loadMarket(true)
}

onMounted(() => {
  void loadMarket(false)
})
</script>

<template>
  <div class="poe2-market-page">
    <div class="page-heading">
      <div>
        <h1>石板词缀市集看板</h1>
        <p class="page-subtitle">接收本地客户端按档位上报的原始标价，服务端统一按最新通货汇率换算展示</p>
      </div>
      <div class="market-toolbar">
        <el-radio-group v-model="unit" size="default" @change="() => loadMarket(false)">
          <el-radio-button value="exalted">崇高石 (E)</el-radio-button>
          <el-radio-button value="divine">神圣石 (D)</el-radio-button>
        </el-radio-group>
        <el-button v-if="canRefreshRates" :icon="Refresh" :loading="refreshingRates" @click="handleRefreshRates">
          刷新汇率并重算
        </el-button>
        <el-button :icon="Refresh" :loading="refreshingCatalog" @click="handleRefreshCatalog">
          同步目录
        </el-button>
      </div>
    </div>

    <el-alert v-if="errorMsg" :title="errorMsg" type="error" show-icon :closable="false" class="mb-16" />

    <el-card shadow="never" class="mb-16">
      <div class="rate-bar">
        <span><strong>汇率基准：</strong>1 神圣石 = {{ divineRate ?? '-' }} 崇高石 ｜ 1 混沌石 = {{ chaosRate ?? '-' }} 崇高石</span>
        <span><strong>汇率来源：</strong>{{ market?.rates?.source ?? '-' }}</span>
        <span><strong>更新时间：</strong>{{ formatDateTime(market?.rates?.fetchedAt, '-') }}</span>
      </div>
    </el-card>

    <el-card v-loading="loading" shadow="never">
      <div class="filter-bar">
        <el-select v-model="selectedCode" style="width: 200px" placeholder="选择石板类型">
          <el-option v-for="t in market?.tablets ?? []" :key="t.code" :label="t.name" :value="t.code" />
        </el-select>
        <el-radio-group v-model="affixFilter">
          <el-radio-button value="ALL">全部词缀</el-radio-button>
          <el-radio-button value="PREFIX">前缀</el-radio-button>
          <el-radio-button value="SUFFIX">后缀</el-radio-button>
        </el-radio-group>
        <el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索词缀名称或描述..." style="max-width: 280px" />
      </div>

      <el-tabs v-model="activeTab" class="mt-16">
        <el-tab-pane label="全部词缀与档位状态" name="list">
          <el-table v-if="filteredMods.length" :data="filteredMods" row-key="modKey" border stripe>
            <el-table-column type="expand">
              <template #default="{ row }">
                <div class="tier-expand">
                  <el-table :data="(row as TabletModView).rollTiers" size="small" border>
                    <el-table-column prop="tierLabel" label="档位" width="100" />
                    <el-table-column label="Roll 区间" width="120">
                      <template #default="{ row: tier }">{{ formatRollRange(tier as RollTierView) }}</template>
                    </el-table-column>
                    <el-table-column label="加载状态" width="140">
                      <template #default="{ row: tier }">
                        <el-tag :type="tierStatusType(tier as RollTierView)" size="small">{{ tierStatusText(tier as RollTierView) }}</el-tag>
                      </template>
                    </el-table-column>
                    <el-table-column prop="totalCount" label="在售总数" width="90" />
                    <el-table-column label="最低价" width="110">
                      <template #default="{ row: tier }">{{ formatPrice(tier as RollTierView, 'min') }}</template>
                    </el-table-column>
                    <el-table-column label="中位价" width="110">
                      <template #default="{ row: tier }">{{ formatPrice(tier as RollTierView, 'median') }}</template>
                    </el-table-column>
                    <el-table-column label="最近上报时间" min-width="180">
                      <template #default="{ row: tier }">{{ formatDateTime((tier as RollTierView).lastLoadedAt, '-') }}</template>
                    </el-table-column>
                  </el-table>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="84">
              <template #default="{ row }">
                <el-tag :type="row.generationType === 'PREFIX' ? 'primary' : 'success'" size="small">
                  {{ row.generationType === 'PREFIX' ? '前缀' : '后缀' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="词缀名称" min-width="150" />
            <el-table-column prop="description" label="词缀效果" min-width="260" />
            <el-table-column label="最低档状态" width="140">
              <template #default="{ row }">
                <el-tag v-if="row.lowestRollPrice" :type="tierStatusType(row.lowestRollPrice)" size="small">
                  {{ tierStatusText(row.lowestRollPrice) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最低价" width="110">
              <template #default="{ row }">{{ formatPrice(row.lowestRollPrice, 'min') }}</template>
            </el-table-column>
            <el-table-column label="中位价" width="110">
              <template #default="{ row }">{{ formatPrice(row.lowestRollPrice, 'median') }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="暂无匹配词缀" />
        </el-tab-pane>

        <el-tab-pane label="高价值词缀 TOP10" name="top10">
          <el-table v-if="activeTablet?.topValueMods?.length" :data="activeTablet.topValueMods" border stripe>
            <el-table-column prop="rank" label="排名" width="70" />
            <el-table-column prop="name" label="词缀名称" min-width="150" />
            <el-table-column prop="description" label="词缀效果" min-width="260" />
            <el-table-column label="最低价" width="110">
              <template #default="{ row }">{{ formatPrice(row.lowestRollPrice, 'min') }}</template>
            </el-table-column>
            <el-table-column label="中位价" width="110">
              <template #default="{ row }">{{ formatPrice(row.lowestRollPrice, 'median') }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="暂无已上报价格的高价值词缀" />
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<style scoped>
.poe2-market-page { display: flex; flex-direction: column; gap: 16px; }
.market-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.rate-bar { display: flex; flex-wrap: wrap; gap: 20px; font-size: 13px; color: var(--el-text-color-regular); }
.filter-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
.tier-expand { padding: 8px 16px; }
.mb-16 { margin-bottom: 16px; }
.mt-16 { margin-top: 16px; }
</style>
