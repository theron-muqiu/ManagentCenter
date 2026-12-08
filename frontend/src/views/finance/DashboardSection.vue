<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElDatePicker, ElProgress, ElTable, ElTableColumn, ElTag } from 'element-plus'
import { fetchDashboard, downloadMonthlySummary, budgetStatusLabel, transactionTypeLabel, type Dashboard } from '../../api/finance'
import { createLatestGuard, currentMonth, errorText, formatAmount, formatTime } from './shared'
import { useAuth } from '../../stores/auth'

const route = useRoute()
const router = useRouter()
/** 月份只接受 YYYY-MM，其余退回当前月。 */
const month = ref(typeof route.query.month === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(route.query.month)
  ? route.query.month : currentMonth())
const data = ref<Dashboard | null>(null)
const busy = ref(false)
const message = ref('')

/** 旧响应防回盖：切换月份时晚到的旧结果不得覆盖新结果。 */
const latest = createLatestGuard()

// 撤权后立即清空总览数据，避免权限收回后仍能看到财务概览。
const auth = useAuth()
watch(() => auth.can('menu:finance'), allowed => {
  if (!allowed) {
    data.value = null
    message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
  }
})

/** 月份写回 URL（当前月不写冗余参数）。 */
function syncQuery() {
  const query: Record<string, string> = { ...(route.query as Record<string, string>) }
  if (month.value === currentMonth()) delete query.month
  else query.month = month.value
  const changed = Object.keys(query).some(key => query[key] !== route.query[key])
    || Object.keys(route.query).some(key => query[key] === undefined)
  if (changed) void router.replace({ query })
}

/** 读取总览数据。 */
async function load() {
  const token = latest.pick()
  busy.value = true
  message.value = ''
  try {
    const result = await fetchDashboard(month.value)
    if (!latest.isLatest(token)) return
    data.value = result
  } catch (error) {
    if (latest.isLatest(token)) message.value = errorText(error)
  } finally {
    if (latest.isLatest(token)) busy.value = false
  }
}

/** 导出当月汇总。 */
async function exportSummary() {
  try {
    await downloadMonthlySummary(month.value)
  } catch (error) {
    message.value = errorText(error)
  }
}

onMounted(load)
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <el-date-picker v-model="month" type="month" value-format="YYYY-MM" placeholder="选择月份" :clearable="false" @change="() => { syncQuery(); load() }" />
      <el-button :loading="busy" @click="load">刷新</el-button>
      <el-button @click="exportSummary">导出当月汇总</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>
    <div v-if="data" class="finance-cards">
      <article class="finance-card"><span>本月收入</span><strong>{{ formatAmount(data.summary.income) }}</strong></article>
      <article class="finance-card"><span>本月支出</span><strong>{{ formatAmount(data.summary.expense) }}</strong></article>
      <article class="finance-card"><span>本月退款</span><strong>{{ formatAmount(data.summary.refund) }}</strong></article>
      <article class="finance-card"><span>本月结余</span><strong>{{ formatAmount(data.summary.balance) }}</strong></article>
      <article class="finance-card"><span>储蓄率</span><strong>{{ data.summary.savingsRate === null ? '--' : data.summary.savingsRate + '%' }}</strong></article>
      <article class="finance-card"><span>总资产</span><strong>{{ formatAmount(data.totalAssets) }}</strong></article>
    </div>
    <div v-if="data" class="finance-columns">
      <div class="finance-panel">
        <h3>账户余额</h3>
        <el-table :data="data.accounts" size="small" empty-text="暂无账户">
          <el-table-column prop="name" label="账户" min-width="120" />
          <el-table-column label="余额" min-width="120">
            <template #default="{ row: row }">{{ formatAmount(row.currentBalance) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row: row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="finance-panel">
        <h3>支出分类排行</h3>
        <p v-if="!data.categoryRanking.length" class="finance-empty">本月暂无支出</p>
        <div v-for="item in data.categoryRanking" :key="item.categoryId" class="finance-rank">
          <span>{{ item.categoryName }}</span>
          <span>{{ formatAmount(item.amount) }}（{{ item.ratio }}%）</span>
        </div>
      </div>
      <div class="finance-panel">
        <h3>预算使用情况</h3>
        <p v-if="!data.budget.configured" class="finance-empty">未设置预算</p>
        <template v-else>
          <div v-if="data.budget.total" class="finance-budget-total">
            <div class="finance-rank">
              <span>总预算</span>
              <span>{{ formatAmount(data.budget.total.usedAmount) }} / {{ formatAmount(data.budget.total.budgetAmount) }}</span>
            </div>
            <el-progress :percentage="Math.min(100, Number(data.budget.total.usageRate))"
              :status="data.budget.total.status === 2 ? 'exception' : data.budget.total.status === 1 ? 'warning' : 'success'" />
          </div>
          <div v-for="item in data.budget.categories" :key="item.categoryId" class="finance-budget-row">
            <span>{{ item.categoryName }}</span>
            <span>{{ item.usageRate }}% · {{ budgetStatusLabel[item.status] }}</span>
          </div>
        </template>
      </div>
    </div>
    <div v-if="data" class="finance-panel">
      <h3>最近交易</h3>
      <el-table :data="data.recentTransactions" size="small" empty-text="本月暂无交易">
        <el-table-column label="时间" min-width="160">
          <template #default="{ row: row }">{{ formatTime(row.occurredAt) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row: row }">{{ transactionTypeLabel[row.type] }}</template>
        </el-table-column>
        <el-table-column label="分类" min-width="110">
          <template #default="{ row: row }">{{ row.parentCategoryName || row.categoryName || '—' }}</template>
        </el-table-column>
        <el-table-column label="账户" min-width="110">
          <template #default="{ row: row }">{{ row.fromAccountName || row.toAccountName || '—' }}</template>
        </el-table-column>
        <el-table-column label="金额" min-width="110">
          <template #default="{ row: row }">{{ formatAmount(row.amount) }}</template>
        </el-table-column>
      </el-table>
    </div>
  </section>
</template>
