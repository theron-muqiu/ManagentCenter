<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import {
  ElButton, ElDatePicker, ElDialog, ElDrawer, ElEmpty, ElForm, ElFormItem, ElInput,
  ElMessage, ElMessageBox, ElOption, ElPagination, ElSelect, ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  createCategory, deleteCategory, deleteTransaction, fetchAccounts, fetchCategories, fetchChannels,
  fetchRecycleBin, fetchSummary, fetchTransactions, restoreTransaction, transactionTypeLabel,
  type Account, type CategoryNode, type Channel, type MonthSummary, type RecycleBinItem, type Transaction,
} from '../../api/finance'
import { useAuth } from '../../stores/auth'
import {
  createLatestGuard, currentMonth, errorText,
  financeRefresh, formatAmount, formatTime,
} from './shared'
import QuickRecordDialog from './components/QuickRecordDialog.vue'

const props = defineProps<{
  externalFilter?: { month?: string; from?: string; to?: string; categoryId?: string; accountId?: string; nonce?: number } | null
  openRecordNonce?: number
}>()

const auth = useAuth()

const filters = reactive({
  month: currentMonth(),
  from: '',
  to: '',
  type: '' as '' | number,
  categoryId: '',
  accountId: '',
  channelId: '',
})

const page = ref(1)
const size = ref(20)
const total = ref(0)
const items = ref<Transaction[]>([])
const summary = ref<MonthSummary | null>(null)
const categories = ref<CategoryNode[]>([])
const accounts = ref<Account[]>([])
const channels = ref<Channel[]>([])
const busy = ref(false)
const message = ref('')

const latest = createLatestGuard()

/** 记一笔 / 编辑交易弹窗 */
const dialogVisible = ref(false)
const editing = ref<Transaction | null>(null)

/** 回收站抽屉 */
const recycleVisible = ref(false)
const recycleBusy = ref(false)
const recycleItems = ref<RecycleBinItem[]>([])

/** 轻量分类设置抽屉 */
const categoryDrawerVisible = ref(false)
const newCategory = reactive({
  type: 1 as 0 | 1,
  parentId: '0',
  name: '',
})
const savingCategory = ref(false)

watch(
  () => auth.can('menu:finance'),
  allowed => {
    if (!allowed) {
      items.value = []
      summary.value = null
      accounts.value = []
      channels.value = []
      categories.value = []
      recycleItems.value = []
      message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
    }
  },
)

watch(
  () => props.externalFilter?.nonce,
  () => {
    if (!props.externalFilter) return
    if (props.externalFilter.from && props.externalFilter.to) {
      filters.from = props.externalFilter.from
      filters.to = props.externalFilter.to
      filters.month = props.externalFilter.from.slice(0, 7)
    } else if (props.externalFilter.month) {
      filters.month = props.externalFilter.month
      filters.from = ''
      filters.to = ''
    }
    if (props.externalFilter.categoryId !== undefined) filters.categoryId = props.externalFilter.categoryId
    if (props.externalFilter.accountId !== undefined) filters.accountId = props.externalFilter.accountId
    page.value = 1
    void load()
  },
)

watch(
  () => props.openRecordNonce,
  val => {
    if (val) openCreate()
  },
)

const flatCategories = computed(() => {
  const result: { id: string; label: string; type: number }[] = []
  for (const parent of categories.value) {
    result.push({ id: parent.id, label: parent.name, type: parent.type })
    for (const child of parent.children ?? []) {
      result.push({ id: child.id, label: `${parent.name} / ${child.name}`, type: child.type })
    }
  }
  return result
})

const defaultAccountId = computed(() => {
  if (accounts.value.length === 0) return ''
  const sorted = [...accounts.value].sort((a, b) => a.openingBalanceAt.localeCompare(b.openingBalanceAt))
  return sorted[0]?.id ?? ''
})

async function loadMeta() {
  if (!auth.can('menu:finance')) return
  try {
    const [accList, chList, catList] = await Promise.all([
      fetchAccounts(1), fetchChannels(1), fetchCategories(undefined, 1),
    ])
    accounts.value = accList
    channels.value = chList
    categories.value = catList
  } catch {
    // 忽略元信息加载错误，主列表会提示
  }
}

async function load() {
  if (!auth.can('menu:finance')) return
  const token = latest.pick()
  busy.value = true
  message.value = ''
  try {
    const query = {
      month: filters.from && filters.to ? undefined : filters.month,
      from: filters.from || undefined,
      to: filters.to || undefined,
      type: filters.type === '' ? undefined : filters.type,
      categoryId: filters.categoryId || undefined,
      accountId: filters.accountId || undefined,
      channelId: filters.channelId || undefined,
      page: page.value,
      size: size.value,
    }
    const [listRes, sumRes] = await Promise.all([
      fetchTransactions(query),
      fetchSummary({
        month: filters.month,
        categoryId: filters.categoryId || undefined,
        accountId: filters.accountId || undefined,
      }),
    ])
    if (!latest.isLatest(token)) return
    items.value = listRes.items
    total.value = listRes.total
    summary.value = sumRes
  } catch (error) {
    if (latest.isLatest(token)) message.value = errorText(error)
  } finally {
    if (latest.isLatest(token)) busy.value = false
  }
}

function resetFilters() {
  filters.month = currentMonth()
  filters.from = ''
  filters.to = ''
  filters.type = ''
  filters.categoryId = ''
  filters.accountId = ''
  filters.channelId = ''
  page.value = 1
  void load()
}

function openCreate() {
  editing.value = null
  dialogVisible.value = true
}

function openEdit(row: Transaction) {
  editing.value = row
  dialogVisible.value = true
}

function onRecordSaved() {
  financeRefresh.bump('transactions', 'dashboard')
  void load()
}

async function removeRow(row: Transaction) {
  try {
    await ElMessageBox.confirm(`确认删除这笔 ¥${formatAmount(row.amount)} 的记录？删除后可在回收站恢复。`, '删除账单', {
      type: 'warning',
    })
    await deleteTransaction(row.id, row.version)
    ElMessage.success('已移入回收站')
    financeRefresh.bump('transactions', 'dashboard')
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(errorText(error))
  }
}

async function openRecycle() {
  recycleVisible.value = true
  await loadRecycle()
}

async function loadRecycle() {
  recycleBusy.value = true
  try {
    const res = await fetchRecycleBin(1, 50)
    recycleItems.value = res.items
  } catch (error) {
    ElMessage.error(errorText(error))
  } finally {
    recycleBusy.value = false
  }
}

async function restoreItem(item: RecycleBinItem) {
  try {
    await restoreTransaction(item.id)
    ElMessage.success('已恢复到账单明细')
    await loadRecycle()
    financeRefresh.bump('transactions', 'dashboard')
  } catch (error) {
    ElMessage.error(errorText(error))
  }
}

const topExpenseCategories = computed(() => categories.value.filter(c => c.type === 1))

async function submitNewCategory() {
  const name = newCategory.name.trim()
  if (!name) {
    ElMessage.warning('请输入分类名称')
    return
  }
  savingCategory.value = true
  try {
    await createCategory({
      type: newCategory.type,
      parentId: newCategory.type === 1 ? newCategory.parentId : '0',
      name,
    })
    newCategory.name = ''
    ElMessage.success('分类已添加')
    await loadMeta()
  } catch (error) {
    ElMessage.error(errorText(error))
  } finally {
    savingCategory.value = false
  }
}

async function removeCategory(node: CategoryNode) {
  try {
    await ElMessageBox.confirm(`确认删除分类「${node.name}」？已被账单引用的分类无法删除。`, '删除分类', {
      type: 'warning',
    })
    await deleteCategory(node.id, node.version)
    ElMessage.success('分类已删除')
    await loadMeta()
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(errorText(error))
  }
}

const unlisten = financeRefresh.on(topic => {
  if (topic === 'transactions') void load()
})

onMounted(async () => {
  await loadMeta()
  await load()
})
onBeforeUnmount(unlisten)
</script>

<template>
  <section class="finance-section">
    <header class="details-toolbar">
      <div class="details-toolbar__filters">
        <el-date-picker
          v-model="filters.month"
          type="month"
          value-format="YYYY-MM"
          placeholder="选择月份"
          :clearable="false"
          @change="() => { filters.from = ''; filters.to = ''; page = 1; load() }"
        />
        <el-select v-model="filters.type" placeholder="收支类型" clearable style="width: 130px" @change="() => { page = 1; load() }">
          <el-option label="支出" :value="1" />
          <el-option label="收入" :value="0" />
          <el-option label="转账（不计收支）" :value="2" />
          <el-option label="退款" :value="3" />
          <el-option label="余额校准" :value="4" />
        </el-select>
        <el-select v-model="filters.categoryId" placeholder="全部分类" clearable filterable style="width: 160px" @change="() => { page = 1; load() }">
          <el-option v-for="c in flatCategories" :key="c.id" :label="c.label" :value="c.id" />
        </el-select>
        <el-select v-model="filters.accountId" placeholder="全部钱包" clearable style="width: 140px" @change="() => { page = 1; load() }">
          <el-option v-for="a in accounts" :key="a.id" :label="a.name" :value="a.id" />
        </el-select>
        <el-select v-model="filters.channelId" placeholder="支付渠道" clearable style="width: 120px" @change="() => { page = 1; load() }">
          <el-option v-for="ch in channels" :key="ch.id" :label="ch.name" :value="ch.id" />
        </el-select>
        <el-button @click="resetFilters">重置</el-button>
      </div>
      <div class="details-toolbar__actions">
        <el-button type="primary" @click="openCreate">记一笔</el-button>
      </div>
    </header>

    <div v-if="summary" class="details-summary-strip">
      <span v-if="filters.from && filters.to">区间：<strong>{{ filters.from }} ~ {{ filters.to }}</strong></span>
      <span>当前筛选合计：<strong>{{ total }}</strong> 笔</span>
      <span>月度支出 <strong>¥{{ formatAmount(summary.expense) }}</strong></span>
      <span>月度收入 <strong>¥{{ formatAmount(summary.income) }}</strong></span>
    </div>

    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>

    <el-empty v-if="!busy && items.length === 0" description="当前筛选条件下没有账单记录" />
    <el-table v-else v-loading="busy" :data="items" stripe>
      <el-table-column label="时间" min-width="165">
        <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
      </el-table-column>
      <el-table-column label="类型" width="85">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'danger' : row.type === 0 ? 'success' : 'info'" size="small">
            {{ transactionTypeLabel[row.type] ?? '其他' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="分类" min-width="140">
        <template #default="{ row }">
          {{ row.parentCategoryName ? `${row.parentCategoryName} / ${row.categoryName}` : (row.categoryName || '未分类') }}
        </template>
      </el-table-column>
      <el-table-column label="钱包" min-width="140">
        <template #default="{ row }">
          <span v-if="row.type === 2">{{ row.fromAccountName }} → {{ row.toAccountName }}</span>
          <span v-else>{{ row.fromAccountName || row.toAccountName || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="支付渠道" width="105">
        <template #default="{ row }">
          <el-tag v-if="row.channelName" effect="plain" size="small">{{ row.channelName }}</el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="130" align="right">
        <template #default="{ row }">
          <strong :class="row.type === 1 ? 'amount-out' : (row.type === 0 || row.type === 3) ? 'amount-in' : ''">
            {{ row.type === 1 ? '-' : (row.type === 0 || row.type === 3) ? '+' : '' }}¥{{ formatAmount(row.amount) }}
          </strong>
        </template>
      </el-table-column>
      <el-table-column label="商户 / 备注" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">{{ [row.merchant, row.remark].filter(Boolean).join(' · ') || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="130" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openEdit(row as Transaction)">修改</el-button>
          <el-button link type="danger" size="small" @click="removeRow(row as Transaction)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="details-pagination">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <QuickRecordDialog
      v-model:visible="dialogVisible"
      :editing="editing"
      :accounts="accounts"
      :channels="channels"
      :categories="categories"
      :default-account-id="defaultAccountId"
      @saved="onRecordSaved"
    />

    <el-drawer v-model="recycleVisible" title="回收站（最近删除的账单）" size="560px">
      <el-empty v-if="!recycleBusy && recycleItems.length === 0" description="回收站为空" />
      <el-table v-else v-loading="recycleBusy" :data="recycleItems" stripe>
        <el-table-column label="时间" min-width="150">
          <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
        </el-table-column>
        <el-table-column label="分类" min-width="110">
          <template #default="{ row }">{{ row.categoryName || '未分类' }}</template>
        </el-table-column>
        <el-table-column label="金额" width="100" align="right">
          <template #default="{ row }">¥{{ formatAmount(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="restoreItem(row as RecycleBinItem)">恢复</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <el-drawer v-model="categoryDrawerVisible" title="消费分类设置" size="480px">
      <el-form inline style="margin-bottom: 16px">
        <el-form-item>
          <el-select v-model="newCategory.type" style="width: 90px">
            <el-option label="支出" :value="1" />
            <el-option label="收入" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="newCategory.type === 1">
          <el-select v-model="newCategory.parentId" style="width: 120px">
            <el-option label="一级分类" value="0" />
            <el-option v-for="c in topExpenseCategories" :key="c.id" :label="`归属: ${c.name}`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-input v-model="newCategory.name" maxlength="64" placeholder="输入分类名称" style="width: 150px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingCategory" @click="submitNewCategory">新增</el-button>
        </el-form-item>
      </el-form>
      <el-table :data="categories" row-key="id" default-expand-all stripe>
        <el-table-column prop="name" label="分类名称" min-width="150" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag :type="row.type === 1 ? 'danger' : 'success'" size="small">
              {{ row.type === 1 ? '支出' : '收入' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{ row }">
            <el-button v-if="row.isSystem === 0" link type="danger" size="small" @click="removeCategory(row as CategoryNode)">
              删除
            </el-button>
            <span v-else class="muted">预设</span>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </section>
</template>

<style scoped>
.details-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
  align-items: center;
}
.details-toolbar__filters,
.details-toolbar__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.details-summary-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  padding: 12px 16px;
  background: var(--mc-bg-subtle);
  border: 1px solid var(--mc-border);
  border-radius: 12px;
  font-size: 13px;
  color: var(--mc-text-muted);
}
.amount-out {
  color: var(--mc-danger-text);
  font-variant-numeric: tabular-nums;
}
.amount-in {
  color: var(--mc-income-text);
  font-variant-numeric: tabular-nums;
}
.details-pagination {
  display: flex;
  justify-content: flex-end;
}
</style>
