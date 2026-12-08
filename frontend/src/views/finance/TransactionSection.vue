<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ElButton, ElDatePicker, ElDialog, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox,
  ElOption, ElPagination, ElRadio, ElRadioGroup, ElSelect, ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  createAdjustment, createRefund, createTransaction, createTransfer, deleteTransaction, fetchAccounts,
  fetchCategories, fetchTransaction, fetchTransactions, searchTransactions, updateTransaction,
  transactionTypeLabel, type Account, type CategoryNode, type Transaction, type TransactionDetail,
} from '../../api/finance'
import type { Page } from '../../api/types'
import { useAuth } from '../../stores/auth'
import { AMOUNT_RULE_HINT, amountValid, createLatestGuard, currentMonth, errorText, financeRefresh,
  formatAmount, formatTime, newRequestId, toIso } from './shared'

/** 由导入结果面板跳转时指定要打开详情的交易 ID。 */
const props = defineProps<{ focusTransactionId?: string }>()

/** 筛选与分页写进 URL：刷新或分享后仍保持同一视图。 */
const route = useRoute()
const router = useRouter()

function queryNumber(key: string): number | undefined {
  const value = route.query[key]
  const parsed = typeof value === 'string' ? Number(value) : NaN
  return Number.isFinite(parsed) ? parsed : undefined
}

const month = ref(typeof route.query.month === 'string' && /^\d{4}-\d{2}$/.test(route.query.month)
  ? route.query.month : currentMonth())
const type = ref<number | undefined>(queryNumber('type'))
const accountId = ref(typeof route.query.accountId === 'string' ? route.query.accountId : '')
const keyword = ref('')
const page = ref(queryNumber('page') ?? 1)
const size = ref(20)
const rows = ref<Transaction[]>([])
const total = ref(0)
const busy = ref(false)
const message = ref('')
const accounts = ref<Account[]>([])
const categories = ref<CategoryNode[]>([])

const dialogVisible = ref(false)
const editing = ref(false)
const detailVisible = ref(false)
const detail = ref<TransactionDetail | null>(null)
const submitBusy = ref(false)

const form = reactive({
  id: '', version: '', type: 1, amount: '', categoryId: '', accountId: '', toAccountId: '',
  relatedTransactionId: '', direction: 1, occurredAt: new Date(), merchant: '', remark: '',
})

const categoryOptions = computed(() => {
  const target = form.type === 0 ? 0 : 1
  const options: { id: string; label: string }[] = []
  for (const node of categories.value.filter(item => item.type === target && item.status === 1)) {
    options.push({ id: node.id, label: node.name })
    for (const child of node.children.filter(item => item.status === 1)) options.push({ id: child.id, label: `${node.name} / ${child.name}` })
  }
  return options
})
const enabledAccounts = computed(() => accounts.value.filter(item => item.status === 1))

/** 读取交易列表。 */
/** 把当前筛选写回 URL；空值与默认值不写入。 */
function syncQuery() {
  const query: Record<string, string> = { ...(route.query as Record<string, string>) }
  const put = (key: string, value: string | number | undefined) => {
    if (value === undefined || value === '' ) delete query[key]
    else query[key] = String(value)
  }
  put('month', month.value || undefined)
  put('type', type.value)
  put('accountId', accountId.value || undefined)
  put('page', page.value === 1 ? undefined : page.value)
  const changed = Object.keys(query).some(key => query[key] !== route.query[key])
    || Object.keys(route.query).some(key => query[key] === undefined)
  if (changed) void router.replace({ query })
}

/** 旧响应防回盖：只接受最后一次加载结果。 */
const latest = createLatestGuard()

// 撤权后立即清空已加载数据，避免权限收回后仍能看到旧列表。
const auth = useAuth()
watch(() => auth.can('menu:finance'), allowed => {
  if (!allowed) {
    rows.value = []
    total.value = 0
    dialogVisible.value = false
    message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
  }
})

/** 编辑前的展示值（可能是脱敏值）：未改动时不提交，避免把脱敏值当原文写回。 */
const editOriginal = ref<{ merchant: string; remark: string }>({ merchant: '', remark: '' })

/** 隐私字段提交值：未改动→不传（后端保留）；清空→null；改动→新值。 */
function privateField(next: string, original: string): string | null | undefined {
  if (next === original) return undefined
  return next === '' ? null : next
}

async function load() {
  syncQuery()
  const token = latest.pick()
  busy.value = true
  message.value = ''
  try {
    // 关键字走显式检索（POST），由服务端解密后匹配；无关键字仍用普通列表。
    const data: Page<Transaction> = keyword.value
      ? await searchTransactions({
        month: month.value, type: type.value, accountId: accountId.value, keyword: keyword.value,
        page: page.value, size: size.value,
      })
      : await fetchTransactions({
        month: month.value, type: type.value, accountId: accountId.value, page: page.value, size: size.value,
      })
    if (!latest.isLatest(token)) return
    rows.value = data.items
    total.value = data.total
  } catch (error) {
    message.value = errorText(error)
  } finally {
    if (latest.isLatest(token)) busy.value = false
  }
}

/** 载入账户与分类选项。 */
async function loadOptions() {
  try {
    accounts.value = await fetchAccounts()
    categories.value = await fetchCategories()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 打开新增弹窗。 */
function openCreate() {
  editing.value = false
  Object.assign(form, {
    id: '', version: '', type: 1, amount: '', categoryId: '', accountId: '', toAccountId: '',
    relatedTransactionId: '', direction: 1, occurredAt: new Date(), merchant: '', remark: '',
  })
  dialogVisible.value = true
}

/** 打开编辑弹窗，按当前交易填充字段。 */
async function openEdit(raw: unknown) {
  const row = raw as Transaction
  editing.value = true
  Object.assign(form, {
    id: row.id, version: row.version, type: row.type, amount: row.amount,
    categoryId: row.categoryId ?? '', accountId: row.fromAccountId ?? row.toAccountId ?? '',
    toAccountId: row.type === 2 || row.type === 3 ? row.toAccountId ?? '' : '', relatedTransactionId: row.relatedTransactionId ?? '',
    direction: row.type === 4 ? (row.fromAccountId ? 1 : 0) : 1,
    occurredAt: new Date(row.occurredAt), merchant: row.merchant ?? '', remark: row.remark ?? '',
  })
  editOriginal.value = { merchant: row.merchant ?? '', remark: row.remark ?? '' }
  dialogVisible.value = true
}

/** 提交新增或修改。 */
async function submit() {
  // 与后端一致的金额规则：前端只做即时提示，后端仍是最终依据。
  if (!amountValid(form.amount)) {
    message.value = AMOUNT_RULE_HINT
    return
  }
  submitBusy.value = true
  message.value = ''
  try {
    let result: Transaction
    if (editing.value) {
      result = await updateTransaction(form.id, {
        version: form.version, type: form.type, amount: form.amount,
        categoryId: form.type === 0 || form.type === 1 ? form.categoryId : null,
        fromAccountId: form.type === 1 || form.type === 2 ? form.accountId : form.type === 4 && form.direction === 1 ? form.accountId : null,
        toAccountId: form.type === 0 || form.type === 2 || form.type === 3 ? (form.type === 0 ? form.accountId : form.toAccountId)
          : form.type === 4 && form.direction === 0 ? form.accountId : null,
        relatedTransactionId: form.type === 3 ? form.relatedTransactionId : null,
        occurredAt: toIso(form.occurredAt),
        merchant: privateField(form.merchant, editOriginal.value.merchant),
        remark: privateField(form.remark, editOriginal.value.remark),
      })
    } else {
      const requestId = newRequestId()
      const occurredAt = toIso(form.occurredAt)
      if (form.type === 0 || form.type === 1) {
        result = await createTransaction({
          requestId, type: form.type, amount: form.amount, categoryId: form.categoryId,
          accountId: form.accountId, occurredAt, merchant: form.merchant || null, remark: form.remark || null,
        })
      } else if (form.type === 2) {
        result = await createTransfer({
          requestId, amount: form.amount, fromAccountId: form.accountId, toAccountId: form.toAccountId, occurredAt, remark: form.remark || null,
        })
      } else if (form.type === 3) {
        result = await createRefund(form.relatedTransactionId, {
          requestId, amount: form.amount, toAccountId: form.toAccountId, occurredAt, remark: form.remark || null,
        })
      } else {
        result = await createAdjustment(form.accountId, {
          requestId, direction: form.direction, amount: form.amount, occurredAt, remark: form.remark || null,
        })
      }
    }
    dialogVisible.value = false
    if (result.negativeBalanceWarning) ElMessage.warning('已保存，但该账户余额为负')
    else ElMessage.success('已保存')
    await load()
  } catch (error) {
    message.value = errorText(error)
  } finally {
    submitBusy.value = false
  }
}

/** 打开详情。 */
async function openDetail(raw: unknown) {
  await openDetailById((raw as Transaction).id)
}

/** 按 ID 打开详情；来源不明的 ID 仍由后端校验归属。 */
async function openDetailById(id: string) {
  try {
    detail.value = await fetchTransaction(id)
    detailVisible.value = true
  } catch (error) {
    message.value = errorText(error)
  }
}

watch(() => props.focusTransactionId, id => {
  if (id) void openDetailById(id)
})

/** 删除交易，需二次确认。 */
async function remove(raw: unknown) {
  const row = raw as Transaction
  try {
    await ElMessageBox.confirm('删除后可在回收站 30 天内恢复，确认删除？', '删除交易', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteTransaction(row.id, row.version)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

onMounted(async () => {
  await loadOptions()
  await load()
})

// 导入入账或手工写账后重新加载本分区。
onUnmounted(financeRefresh.on(topic => {
  if (topic === 'transactions' || topic === 'accounts') void load()
}))
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <el-date-picker v-model="month" type="month" value-format="YYYY-MM" :clearable="false" @change="() => { page = 1; load() }" />
      <el-select v-model="type" placeholder="全部类型" clearable style="width: 120px" @change="() => { page = 1; load() }">
        <el-option v-for="(label, value) in transactionTypeLabel" :key="value" :label="label" :value="Number(value)" />
      </el-select>
      <el-select v-model="accountId" placeholder="全部账户" clearable style="width: 140px" @change="() => { page = 1; load() }">
        <el-option v-for="item in accounts" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-input v-model="keyword" placeholder="搜索商户或备注" clearable style="width: 180px" @change="() => { page = 1; load() }" />
      <el-button type="primary" @click="openCreate">记一笔</el-button>
      <el-button :loading="busy" @click="load">刷新</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>
    <el-table :data="rows" size="small" empty-text="本月暂无交易" v-loading="busy">
      <el-table-column label="时间" min-width="160"><template #default="{ row: row }">{{ formatTime(row.occurredAt) }}</template></el-table-column>
      <el-table-column label="类型" width="90"><template #default="{ row: row }">{{ transactionTypeLabel[row.type] }}</template></el-table-column>
      <el-table-column label="分类" min-width="120"><template #default="{ row: row }">{{ row.parentCategoryName || row.categoryName || '—' }}</template></el-table-column>
      <el-table-column label="账户" min-width="130"><template #default="{ row: row }">{{ row.fromAccountName || row.toAccountName }}{{ row.fromAccountName && row.toAccountName ? ' → ' + row.toAccountName : '' }}</template></el-table-column>
      <el-table-column label="金额" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
      <el-table-column prop="merchant" label="商户" min-width="110" />
      <el-table-column prop="remark" label="备注" min-width="140" />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row: row }">
          <el-button link @click="openDetail(row)">详情</el-button>
          <el-button link @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" :page-size="size" :total="total" layout="total, prev, pager, next" @current-change="load" />

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑交易' : '记一笔'" width="520px">
      <el-form label-width="96px">
        <el-form-item label="交易类型">
          <el-radio-group v-model="form.type" :disabled="false">
            <el-radio :value="0">收入</el-radio>
            <el-radio :value="1">支出</el-radio>
            <el-radio :value="2">转账</el-radio>
            <el-radio :value="3">退款</el-radio>
            <el-radio :value="4">账户调整</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="金额">
          <el-input v-model="form.amount" placeholder="例如 35.00" />
        </el-form-item>
        <el-form-item v-if="form.type === 0 || form.type === 1" label="分类">
          <el-select v-model="form.categoryId" placeholder="选择分类" style="width: 100%">
            <el-option v-for="item in categoryOptions" :key="item.id" :label="item.label" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.type !== 3" :label="form.type === 0 ? '转入账户' : form.type === 2 ? '转出账户' : '账户'">
          <el-select v-model="form.accountId" placeholder="选择账户" style="width: 100%">
            <el-option v-for="item in enabledAccounts" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.type === 2 || form.type === 3" label="转入账户">
          <el-select v-model="form.toAccountId" placeholder="选择账户" style="width: 100%">
            <el-option v-for="item in enabledAccounts" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.type === 3" label="原支出 ID">
          <el-input v-model="form.relatedTransactionId" placeholder="填写原支出交易 ID" />
        </el-form-item>
        <el-form-item v-if="form.type === 4" label="调整方向">
          <el-radio-group v-model="form.direction">
            <el-radio :value="0">增加</el-radio>
            <el-radio :value="1">减少</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="交易时间">
          <el-date-picker v-model="form.occurredAt" type="datetime" :clearable="false" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="form.type === 0 || form.type === 1" label="商户">
          <el-input v-model="form.merchant" maxlength="128" placeholder="选填" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="200" placeholder="选填，最多 200 字" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitBusy" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="交易详情" width="560px">
      <template v-if="detail">
        <p>交易编号：{{ detail.transactionNo }}（{{ transactionTypeLabel[detail.type] }}）</p>
        <p>金额：{{ formatAmount(detail.amount) }}</p>
        <p>分类：{{ detail.parentCategoryName || detail.categoryName || '—' }}</p>
        <p>时间：{{ formatTime(detail.occurredAt) }}</p>
        <p v-if="detail.type === 1">已退款：{{ formatAmount(detail.refundedAmount) }}，剩余可退：{{ formatAmount(detail.refundableAmount) }}</p>
        <el-table :data="detail.entries" size="small">
          <el-table-column prop="accountName" label="账户" min-width="120" />
          <el-table-column label="方向" width="80"><template #default="{ row: row }">{{ row.direction === 0 ? '流入' : '流出' }}</template></el-table-column>
          <el-table-column label="金额" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
        </el-table>
      </template>
    </el-dialog>
  </section>
</template>
