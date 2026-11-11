<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElButton, ElDatePicker, ElInput, ElMessage, ElProgress, ElTable, ElTableColumn, ElTag } from 'element-plus'
import {
  fetchBudget, fetchBudgetHistory, fetchBudgetProgress, fetchCategories, saveBudget,
  budgetStatusLabel, type Budget, type BudgetMonthSummary, type BudgetProgress, type CategoryNode,
} from '../../api/finance'
import { currentMonth, errorText, formatAmount } from './shared'

const month = ref(currentMonth())
const budget = ref<Budget | null>(null)
const progress = ref<BudgetProgress | null>(null)
const history = ref<BudgetMonthSummary[]>([])
const expenseCategories = ref<CategoryNode[]>([])
const message = ref('')
const busy = ref(false)
const totalAmount = ref('')
const categoryAmounts = reactive<Record<string, string>>({})

/** 读取预算配置、进度与历史。 */
async function load() {
  busy.value = true
  message.value = ''
  try {
    budget.value = await fetchBudget(month.value)
    progress.value = await fetchBudgetProgress(month.value)
    const page = await fetchBudgetHistory(1, 12)
    history.value = page.items
    totalAmount.value = budget.value.totalAmount ?? ''
    for (const key of Object.keys(categoryAmounts)) delete categoryAmounts[key]
    for (const item of budget.value.categoryBudgets) categoryAmounts[item.categoryId] = item.amount
  } catch (error) {
    message.value = errorText(error)
  } finally {
    busy.value = false
  }
}

/** 载入一级支出分类。 */
async function loadCategories() {
  try {
    const tree = await fetchCategories(1, 1)
    expenseCategories.value = tree
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 保存整月预算。 */
async function submit() {
  message.value = ''
  const categoryBudgets = Object.entries(categoryAmounts)
    .filter(([, amount]) => amount !== '')
    .map(([categoryId, amount]) => ({ categoryId, amount }))
  try {
    const saved = await saveBudget(month.value, { totalAmount: totalAmount.value, categoryBudgets })
    if (saved.overTotalBudget) ElMessage.warning('已保存，但分类预算合计超过总预算')
    else ElMessage.success('已保存')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

onMounted(async () => {
  await loadCategories()
  await load()
})
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <el-date-picker v-model="month" type="month" value-format="YYYY-MM" :clearable="false" @change="load" />
      <el-button :loading="busy" @click="load">刷新</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>

    <div class="finance-panel">
      <h3>整月预算配置</h3>
      <div class="finance-budget-form">
        <label>总预算<el-input v-model="totalAmount" placeholder="例如 8000.00" style="width: 160px" /></label>
        <label v-for="category in expenseCategories" :key="category.id">
          {{ category.name }}
          <el-input v-model="categoryAmounts[category.id]" placeholder="0.00" style="width: 130px" />
        </label>
      </div>
      <el-button type="primary" @click="submit">保存整月预算</el-button>
    </div>

    <div class="finance-panel">
      <h3>预算使用情况</h3>
      <p v-if="!progress || !progress.configured" class="finance-empty">未设置预算</p>
      <template v-else>
        <div v-if="progress.total" class="finance-budget-total">
          <div class="finance-rank">
            <span>总预算</span>
            <span>{{ formatAmount(progress.total.usedAmount) }} / {{ formatAmount(progress.total.budgetAmount) }} · {{ budgetStatusLabel[progress.total.status] }}</span>
          </div>
          <el-progress :percentage="Math.min(100, Number(progress.total.usageRate))"
            :status="progress.total.status === 2 ? 'exception' : progress.total.status === 1 ? 'warning' : 'success'" />
        </div>
        <el-table :data="progress.categories" size="small" empty-text="未设置分类预算">
          <el-table-column prop="categoryName" label="分类" min-width="130" />
          <el-table-column label="预算" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.budgetAmount) }}</template></el-table-column>
          <el-table-column label="已使用" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.usedAmount) }}</template></el-table-column>
          <el-table-column label="使用率" width="100"><template #default="{ row: row }">{{ row.usageRate }}%</template></el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row: row }">
              <el-tag size="small" :type="row.status === 2 ? 'danger' : row.status === 1 ? 'warning' : 'success'">{{ budgetStatusLabel[row.status] }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </div>

    <div class="finance-panel">
      <h3>历史预算</h3>
      <el-table :data="history" size="small" empty-text="暂无历史预算">
        <el-table-column prop="month" label="月份" width="110" />
        <el-table-column label="总预算" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.totalAmount) }}</template></el-table-column>
        <el-table-column label="已使用" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.usedAmount) }}</template></el-table-column>
        <el-table-column label="使用率" width="100"><template #default="{ row: row }">{{ row.usageRate }}%</template></el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row: row }">
            <el-tag size="small" :type="row.status === 2 ? 'danger' : row.status === 1 ? 'warning' : 'success'">{{ budgetStatusLabel[row.status] }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </section>
</template>
