<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElDatePicker, ElMessage, ElOption, ElSelect, ElTable, ElTableColumn } from 'element-plus'
import {
  downloadMonthlySummary, downloadMonthlyTrend, fetchAccountAnalysis, fetchCategoryStats, fetchTrend, fetchYearly,
  accountTypeLabel, type AccountAnalysis, type CategoryStatResult, type Trend, type YearlyReport,
} from '../../api/finance'
import { createLatestGuard, currentMonth, errorText, formatAmount } from './shared'
import { useAuth } from '../../stores/auth'

const route = useRoute()
const router = useRouter()
/** 月份类参数只接受 YYYY-MM，其余退回当前月。 */
const monthFromQuery = (key: string) => {
  const value = route.query[key]
  return typeof value === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(value) ? value : currentMonth()
}
const month = ref(monthFromQuery('month'))
const fromMonth = ref(monthFromQuery('fromMonth'))
const toMonth = ref(monthFromQuery('toMonth'))
/** 粒度只允许既定枚举值。 */
/** 粒度只允许既定枚举值（按月/按周/按日）。 */
const granularity = ref(['MONTH', 'WEEK', 'DAY'].includes(String(route.query.granularity))
  ? String(route.query.granularity) : 'MONTH')
const trend = ref<Trend | null>(null)
const categories = ref<CategoryStatResult | null>(null)
const accounts = ref<AccountAnalysis[]>([])
const yearly = ref<YearlyReport | null>(null)
const year = ref(/^\d{4}$/.test(String(route.query.year)) ? Number(route.query.year) : new Date().getFullYear())
const message = ref('')

/** 每块数据各自防回盖：切换月份/年份时旧响应不得覆盖新结果。 */
const trendGuard = createLatestGuard()
const categoryGuard = createLatestGuard()
const accountGuard = createLatestGuard()
const yearlyGuard = createLatestGuard()

/** 筛选写回 URL，便于刷新/分享后恢复到同一视图。 */
function syncQuery() {
  const query: Record<string, string> = { ...(route.query as Record<string, string>) }
  const put = (key: string, value: string | number | undefined) => {
    if (value === undefined || value === '') delete query[key]
    else query[key] = String(value)
  }
  put('month', month.value)
  put('fromMonth', fromMonth.value)
  put('toMonth', toMonth.value)
  put('granularity', granularity.value === 'MONTH' ? undefined : granularity.value)
  put('year', year.value)
  const changed = Object.keys(query).some(key => query[key] !== route.query[key])
    || Object.keys(route.query).some(key => query[key] === undefined)
  if (changed) void router.replace({ query })
}
watch([month, fromMonth, toMonth, granularity, year], syncQuery)

// 撤权后清空所有报告数据，避免权限收回后仍能看到财务分析。
const auth = useAuth()
watch(() => auth.can('menu:finance'), allowed => {
  if (!allowed) {
    trend.value = null
    categories.value = null
    accounts.value = []
    yearly.value = null
    message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
  }
})

/** 读取趋势。 */
async function loadTrend() {
  const token = trendGuard.pick()
  try {
    const data = await fetchTrend(fromMonth.value, toMonth.value, granularity.value)
    if (!trendGuard.isLatest(token)) return
    trend.value = data
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取分类统计。 */
async function loadCategories() {
  const token = categoryGuard.pick()
  try {
    const data = await fetchCategoryStats(month.value, 1)
    if (!categoryGuard.isLatest(token)) return
    categories.value = data
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取账户分析。 */
async function loadAccounts() {
  const token = accountGuard.pick()
  try {
    const data = await fetchAccountAnalysis()
    if (!accountGuard.isLatest(token)) return
    accounts.value = data
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取年度报告。 */
async function loadYearly() {
  const token = yearlyGuard.pick()
  try {
    const data = await fetchYearly(year.value)
    if (!yearlyGuard.isLatest(token)) return
    yearly.value = data
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 导出月度汇总。 */
async function exportSummary() {
  try {
    await downloadMonthlySummary(month.value)
  } catch (error) {
    ElMessage.error(errorText(error))
  }
}

/** 导出按月趋势。 */
async function exportTrend() {
  try {
    await downloadMonthlyTrend(fromMonth.value, toMonth.value)
  } catch (error) {
    ElMessage.error(errorText(error))
  }
}

onMounted(async () => {
  await Promise.all([loadTrend(), loadCategories(), loadAccounts(), loadYearly()])
})
</script>

<template>
  <section class="finance-section">
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>

    <div class="finance-panel">
      <h3>收支趋势</h3>
      <header class="finance-toolbar">
        <el-date-picker v-model="fromMonth" type="month" value-format="YYYY-MM" :clearable="false" />
        <el-date-picker v-model="toMonth" type="month" value-format="YYYY-MM" :clearable="false" />
        <el-select v-model="granularity" style="width: 120px">
          <el-option label="按月" value="MONTH" />
          <el-option label="按周" value="WEEK" />
          <el-option label="按日" value="DAY" />
        </el-select>
        <el-button @click="loadTrend">查询</el-button>
        <el-button @click="exportTrend">导出按月趋势 CSV</el-button>
      </header>
      <el-table :data="trend?.points ?? []" size="small" empty-text="该区间无数据" max-height="320">
        <el-table-column prop="period" label="期间" width="120" />
        <el-table-column label="收入" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.income) }}</template></el-table-column>
        <el-table-column label="支出" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.expense) }}</template></el-table-column>
        <el-table-column label="退款" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.refund) }}</template></el-table-column>
        <el-table-column label="结余" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.balance) }}</template></el-table-column>
      </el-table>
    </div>

    <div class="finance-panel">
      <h3>分类统计</h3>
      <header class="finance-toolbar">
        <el-date-picker v-model="month" type="month" value-format="YYYY-MM" :clearable="false" />
        <el-button @click="loadCategories">查询</el-button>
        <el-button @click="exportSummary">导出当月汇总 CSV</el-button>
      </header>
      <p class="finance-hint">当月支出合计：{{ formatAmount(categories?.total ?? '0.00') }}</p>
      <el-table :data="categories?.items ?? []" size="small" empty-text="该月无支出">
        <el-table-column prop="categoryName" label="一级分类" min-width="150" />
        <el-table-column label="金额" min-width="120"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
        <el-table-column label="占比" width="100"><template #default="{ row: row }">{{ row.ratio }}%</template></el-table-column>
      </el-table>
    </div>

    <div class="finance-panel">
      <h3>账户分析（本年）</h3>
      <el-table :data="accounts" size="small" empty-text="暂无账户">
        <el-table-column prop="accountName" label="账户" min-width="130" />
        <el-table-column label="类型" width="100"><template #default="{ row: row }">{{ accountTypeLabel[row.accountType] }}</template></el-table-column>
        <el-table-column label="当前余额" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.currentBalance) }}</template></el-table-column>
        <el-table-column label="收入" min-width="100"><template #default="{ row: row }">{{ formatAmount(row.income) }}</template></el-table-column>
        <el-table-column label="支出" min-width="100"><template #default="{ row: row }">{{ formatAmount(row.expense) }}</template></el-table-column>
        <el-table-column label="转入" min-width="100"><template #default="{ row: row }">{{ formatAmount(row.transferIn) }}</template></el-table-column>
        <el-table-column label="转出" min-width="100"><template #default="{ row: row }">{{ formatAmount(row.transferOut) }}</template></el-table-column>
      </el-table>
    </div>

    <div class="finance-panel">
      <h3>年度报告</h3>
      <header class="finance-toolbar">
        <el-input v-model.number="year" style="width: 120px" />
        <el-button @click="loadYearly">查询</el-button>
      </header>
      <div v-if="yearly" class="finance-cards">
        <article class="finance-card"><span>全年收入</span><strong>{{ formatAmount(yearly.income) }}</strong></article>
        <article class="finance-card"><span>全年支出</span><strong>{{ formatAmount(yearly.expense) }}</strong></article>
        <article class="finance-card"><span>全年退款</span><strong>{{ formatAmount(yearly.refund) }}</strong></article>
        <article class="finance-card"><span>全年结余</span><strong>{{ formatAmount(yearly.balance) }}</strong></article>
        <article class="finance-card"><span>最大单笔支出</span><strong>{{ yearly.maxExpense ? formatAmount(yearly.maxExpense.amount) : '--' }}</strong></article>
        <article class="finance-card"><span>最高消费月份</span><strong>{{ yearly.maxExpenseMonth ?? '--' }}</strong></article>
      </div>
      <el-table v-if="yearly" :data="yearly.months" size="small">
        <el-table-column prop="period" label="月份" width="110" />
        <el-table-column label="收入" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.income) }}</template></el-table-column>
        <el-table-column label="支出" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.expense) }}</template></el-table-column>
        <el-table-column label="退款" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.refund) }}</template></el-table-column>
        <el-table-column label="结余" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.balance) }}</template></el-table-column>
      </el-table>
      <el-table v-if="yearly && yearly.categoryRanking.length" :data="yearly.categoryRanking" size="small">
        <el-table-column prop="categoryName" label="分类排行" min-width="150" />
        <el-table-column label="金额" min-width="120"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
        <el-table-column label="占比" width="100"><template #default="{ row: row }">{{ row.ratio }}%</template></el-table-column>
      </el-table>
    </div>
  </section>
</template>
