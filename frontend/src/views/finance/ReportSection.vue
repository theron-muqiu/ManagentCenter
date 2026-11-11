<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton, ElDatePicker, ElMessage, ElOption, ElSelect, ElTable, ElTableColumn } from 'element-plus'
import {
  downloadMonthlySummary, downloadMonthlyTrend, fetchAccountAnalysis, fetchCategoryStats, fetchTrend, fetchYearly,
  accountTypeLabel, type AccountAnalysis, type CategoryStatResult, type Trend, type YearlyReport,
} from '../../api/finance'
import { currentMonth, errorText, formatAmount } from './shared'

const month = ref(currentMonth())
const fromMonth = ref(currentMonth())
const toMonth = ref(currentMonth())
const granularity = ref('MONTH')
const trend = ref<Trend | null>(null)
const categories = ref<CategoryStatResult | null>(null)
const accounts = ref<AccountAnalysis[]>([])
const yearly = ref<YearlyReport | null>(null)
const year = ref(new Date().getFullYear())
const message = ref('')

/** 读取趋势。 */
async function loadTrend() {
  try {
    trend.value = await fetchTrend(fromMonth.value, toMonth.value, granularity.value)
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取分类统计。 */
async function loadCategories() {
  try {
    categories.value = await fetchCategoryStats(month.value, 1)
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取账户分析。 */
async function loadAccounts() {
  try {
    accounts.value = await fetchAccountAnalysis()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 读取年度报告。 */
async function loadYearly() {
  try {
    yearly.value = await fetchYearly(year.value)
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
