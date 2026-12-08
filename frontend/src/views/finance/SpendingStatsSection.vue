<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  ElButton, ElButtonGroup, ElDatePicker, ElEmpty, ElRadioButton, ElRadioGroup,
  ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  fetchAccounts,
  fetchCategories,
  fetchChannels,
  fetchStatsPanel,
  type Account,
  type CategoryNode,
  type Channel,
  type StatsPanel,
  type Transaction,
} from '../../api/finance'
import { useAuth } from '../../stores/auth'
import { createLatestGuard, errorText, formatAmount, formatTime } from './shared'
import WalletCarouselCard from './components/WalletCarouselCard.vue'
import TrendLineChart from './components/TrendLineChart.vue'
import CategoryTop10BarChart from './components/CategoryTop10BarChart.vue'
import CategoryPieChart from './components/CategoryPieChart.vue'
import QuickRecordDialog from './components/QuickRecordDialog.vue'

const emit = defineEmits<{
  (e: 'goDetails', filter?: { from?: string; to?: string; categoryId?: string; accountId?: string }): void
}>()

const auth = useAuth()
const guard = createLatestGuard()
const loading = ref(false)
const message = ref('')
const panel = ref<StatsPanel | null>(null)

const accounts = ref<Account[]>([])
const channels = ref<Channel[]>([])
const categories = ref<CategoryNode[]>([])

const preset = ref<'week' | 'month' | 'year' | 'custom'>('month')
const dateRange = ref<[string, string]>(monthBounds())
const granularity = ref<'DAY' | 'WEEK' | 'MONTH' | 'YEAR'>('DAY')
const categoryLevel = ref<'PARENT' | 'LEAF'>('PARENT')

const dialogVisible = ref(false)
const editingTx = ref<Transaction | null>(null)
const quickWalletId = ref<string | undefined>(undefined)

function pad(n: number) {
  return String(n).padStart(2, '0')
}

function toYmd(d: Date) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function monthBounds(): [string, string] {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  const end = new Date(now.getFullYear(), now.getMonth() + 1, 0)
  return [toYmd(start), toYmd(end)]
}

function weekBounds(): [string, string] {
  const now = new Date()
  const day = now.getDay() || 7
  const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - day + 1)
  const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 6)
  return [toYmd(start), toYmd(end)]
}

function yearBounds(): [string, string] {
  const y = new Date().getFullYear()
  return [`${y}-01-01`, `${y}-12-31`]
}

const isNegativeNet = computed(() => panel.value ? Number(panel.value.periodNet) < 0 : false)

async function loadMeta() {
  if (!auth.can('menu:finance')) return
  try {
    const [accs, chs, cats] = await Promise.all([fetchAccounts(), fetchChannels(), fetchCategories()])
    accounts.value = accs
    channels.value = chs
    categories.value = cats
  } catch {
    // 元信息加载失败时不阻断统计面板渲染
  }
}

async function load() {
  if (!auth.can('menu:finance')) {
    panel.value = null
    return
  }
  const ticket = guard.pick()
  loading.value = true
  message.value = ''
  try {
    const [from, to] = dateRange.value
    const data = await fetchStatsPanel({
      from,
      to,
      granularity: granularity.value,
      categoryLevel: categoryLevel.value,
    })
    if (!guard.isLatest(ticket)) return
    panel.value = data
  } catch (err) {
    if (!guard.isLatest(ticket)) return
    message.value = errorText(err)
  } finally {
    if (guard.isLatest(ticket)) loading.value = false
  }
}

function selectPreset(next: 'week' | 'month' | 'year') {
  preset.value = next
  if (next === 'week') dateRange.value = weekBounds()
  else if (next === 'month') dateRange.value = monthBounds()
  else dateRange.value = yearBounds()
  void load()
}

function onCustomRangeChange(val: [string, string] | null) {
  if (!val || val.length !== 2) return
  preset.value = 'custom'
  dateRange.value = val
  void load()
}

function onGranularityChange(val: 'DAY' | 'WEEK' | 'MONTH' | 'YEAR') {
  granularity.value = val
  if (preset.value !== 'custom') {
    if (val === 'MONTH') {
      preset.value = 'year'
      dateRange.value = yearBounds()
    } else if (val === 'DAY' && preset.value === 'year') {
      preset.value = 'month'
      dateRange.value = monthBounds()
    }
  }
  void load()
}

function openQuickRecord(walletId?: string) {
  editingTx.value = null
  quickWalletId.value = walletId
  dialogVisible.value = true
}

function openEditExpense(tx: Transaction) {
  editingTx.value = tx
  quickWalletId.value = undefined
  dialogVisible.value = true
}

function onSaved() {
  void load()
}

watch(() => auth.can('menu:finance'), can => {
  if (!can) {
    panel.value = null
    return
  }
  void loadMeta()
  void load()
})

onMounted(() => {
  void loadMeta()
  void load()
})
</script>

<template>
  <div v-loading="loading" class="stats-workspace">
    <section class="finance-panel stats-filter-bar">
      <div class="stats-filter-bar__left">
        <el-button-group>
          <el-button :type="preset === 'week' ? 'primary' : 'default'" @click="selectPreset('week')">本周</el-button>
          <el-button :type="preset === 'month' ? 'primary' : 'default'" @click="selectPreset('month')">本月</el-button>
          <el-button :type="preset === 'year' ? 'primary' : 'default'" @click="selectPreset('year')">本年</el-button>
        </el-button-group>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="false"
          style="width: 250px"
          @change="onCustomRangeChange"
        />
        <el-radio-group v-model="categoryLevel" size="small" @change="load">
          <el-radio-button value="PARENT">按一级分类汇总</el-radio-button>
          <el-radio-button value="LEAF">按二级分类明细</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="panel" class="stats-filter-bar__kpis">
        <span>期间支出 <strong class="amount-out tabular-num">¥{{ formatAmount(panel.periodExpense) }}</strong></span>
        <span>期间收入 <strong class="amount-in tabular-num">¥{{ formatAmount(panel.periodIncome) }}</strong></span>
        <span>
          净结余
          <strong class="tabular-num" :class="isNegativeNet ? 'amount-out' : 'amount-in'">
            {{ isNegativeNet ? `-¥${formatAmount(panel.periodNet.slice(1))}` : `¥${formatAmount(panel.periodNet)}` }}
          </strong>
        </span>
      </div>
    </section>

    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>

    <template v-if="panel">
      <WalletCarouselCard
        :wallets="panel.wallets"
        :total-balance="panel.totalBalance"
        @select-wallet="walletId => emit('goDetails', { from: panel?.from, to: panel?.to, accountId: walletId })"
        @quick-record="walletId => openQuickRecord(walletId)"
      />

      <TrendLineChart
        :points="panel.trend"
        :granularity="granularity"
        @change-granularity="onGranularityChange"
      />

      <div class="stats-charts-grid">
        <CategoryTop10BarChart
          :items="panel.expenseTop10Categories"
          @select-category="categoryId => emit('goDetails', { from: panel?.from, to: panel?.to, categoryId })"
        />
        <CategoryPieChart
          :items="panel.expenseCategoryPie"
          :total-expense="panel.periodExpense"
          @select-category="categoryId => emit('goDetails', { from: panel?.from, to: panel?.to, categoryId })"
        />
      </div>

      <section class="finance-panel">
        <div class="top10-header">
          <div>
            <h3>消费最高 TOP10 记录</h3>
            <p class="muted">{{ panel.from }} 至 {{ panel.to }} 单笔金额最高前 10 笔支出</p>
          </div>
          <el-button link type="primary" @click="emit('goDetails', { from: panel.from, to: panel.to })">查看全部明细 →</el-button>
        </div>

        <el-empty v-if="panel.top10Expenses.length === 0" description="所选区间内暂无消费记录" :image-size="60" />

        <el-table v-else :data="panel.top10Expenses" stripe @row-click="openEditExpense">
          <el-table-column type="index" label="#" width="38" />
          <el-table-column label="时间" width="132">
            <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
          </el-table-column>
          <el-table-column label="类型目录" min-width="92" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.parentCategoryName ? `${row.parentCategoryName} / ${row.categoryName}` : (row.categoryName || '未分类') }}
            </template>
          </el-table-column>
          <el-table-column label="钱包" min-width="76" show-overflow-tooltip>
            <template #default="{ row }">{{ row.fromAccountName || '—' }}</template>
          </el-table-column>
          <el-table-column label="支付渠道" width="76">
            <template #default="{ row }">
              <el-tag v-if="row.channelName" size="small" effect="plain">{{ row.channelName }}</el-tag>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="商户 / 备注" min-width="80" show-overflow-tooltip>
            <template #default="{ row }">{{ [row.merchant, row.remark].filter(Boolean).join(' · ') || '—' }}</template>
          </el-table-column>
          <el-table-column label="金额" width="90" align="right">
            <template #default="{ row }">
              <strong class="amount-out tabular-num">-¥{{ formatAmount(row.amount) }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="52" align="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click.stop="openEditExpense(row as Transaction)">修改</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </template>

    <QuickRecordDialog
      v-model:visible="dialogVisible"
      :editing="editingTx"
      :accounts="accounts"
      :channels="channels"
      :categories="categories"
      :default-account-id="quickWalletId"
      @saved="onSaved"
    />
  </div>
</template>

<style scoped>
.stats-workspace {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.stats-filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.stats-filter-bar__left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.stats-filter-bar__kpis {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  font-size: 14px;
}
.stats-charts-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.top10-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}
.top10-header h3 {
  margin: 0 0 2px;
  font-size: 16px;
}
@media (max-width: 960px) {
  .stats-charts-grid {
    grid-template-columns: 1fr;
  }
}
</style>
