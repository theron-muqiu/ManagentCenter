<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import {
  ElButton, ElDatePicker, ElDialog, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox,
  ElOption, ElPagination, ElRadio, ElRadioGroup, ElSelect, ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  changeAccountStatus, createAccount, createAdjustment, deleteAccount, fetchAccountEntries, fetchAccounts,
  updateAccount, accountTypeLabel, type Account, type AccountEntry,
} from '../../api/finance'
import { useAuth } from '../../stores/auth'
import { AMOUNT_RULE_HINT, amountValid, createLatestGuard, errorText, financeRefresh, formatAmount,
  formatTime, newRequestId, toIso } from './shared'

const rows = ref<Account[]>([])
const busy = ref(false)
const message = ref('')
const dialogVisible = ref(false)
const editing = ref(false)
const submitBusy = ref(false)
const entriesVisible = ref(false)
const entryRows = ref<AccountEntry[]>([])
const entryTotal = ref(0)
const entryPage = ref(1)
const entryAccount = ref<Account | null>(null)
const adjustVisible = ref(false)
const adjustTarget = ref<Account | null>(null)
const adjustForm = reactive({ direction: 1, amount: '', occurredAt: new Date(), remark: '' })

const form = reactive({
  id: '', version: '', name: '', accountType: 1, openingBalance: '0.00',
  openingBalanceAt: new Date(), icon: '', color: '', sortOrder: 0, remark: '',
})

/** 读取账户列表。 */
/** 旧响应防回盖：只接受最后一次加载结果。 */
const latest = createLatestGuard()

// 撤权后立即清空账户列表与余额展示。
const auth = useAuth()
watch(() => auth.can('menu:finance'), allowed => {
  if (!allowed) {
    rows.value = []
    message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
  }
})

async function load() {
  const token = latest.pick()
  busy.value = true
  message.value = ''
  try {
    const data = await fetchAccounts()
    if (!latest.isLatest(token)) return
    rows.value = data
  } catch (error) {
    message.value = errorText(error)
  } finally {
    if (latest.isLatest(token)) busy.value = false
  }
}

/** 打开新增账户弹窗。 */
function openCreate() {
  editing.value = false
  Object.assign(form, {
    id: '', version: '', name: '', accountType: 1, openingBalance: '0.00',
    openingBalanceAt: new Date(), icon: '', color: '', sortOrder: 0, remark: '',
  })
  dialogVisible.value = true
}

/** 打开编辑账户弹窗。 */
function openEdit(raw: unknown) {
  const row = raw as Account
  editing.value = true
  Object.assign(form, {
    id: row.id, version: row.version, name: row.name, accountType: row.accountType,
    openingBalance: row.openingBalance, openingBalanceAt: new Date(row.openingBalanceAt),
    icon: row.icon ?? '', color: row.color ?? '', sortOrder: row.sortOrder, remark: row.remark ?? '',
  })
  dialogVisible.value = true
}

/** 期初余额允许 0 与负数，但仍需两位小数以内的合法数字。 */
function openingBalanceValid(): boolean {
  return /^-?\d{1,12}(\.\d{1,2})?$/.test(String(form.openingBalance).trim())
}

/** 保存账户资料。 */
async function submit() {
  if (!openingBalanceValid()) {
    message.value = '期初余额需为数字，最多两位小数'
    return
  }
  submitBusy.value = true
  message.value = ''
  try {
    const body = {
      name: form.name, accountType: form.accountType, openingBalance: form.openingBalance,
      openingBalanceAt: toIso(form.openingBalanceAt), icon: form.icon || null, color: form.color || null,
      sortOrder: form.sortOrder, remark: form.remark || null,
    }
    if (editing.value) await updateAccount(form.id, { version: form.version, ...body })
    else await createAccount(body)
    dialogVisible.value = false
    ElMessage.success('已保存')
    await load()
  } catch (error) {
    message.value = errorText(error)
  } finally {
    submitBusy.value = false
  }
}

/** 启用或停用账户。 */
async function toggleStatus(raw: unknown) {
  const row = raw as Account
  try {
    await changeAccountStatus(row.id, { version: row.version, status: row.status === 1 ? 0 : 1 })
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 删除未被引用的账户。 */
async function remove(raw: unknown) {
  const row = raw as Account
  try {
    await ElMessageBox.confirm('仅未被任何交易引用的账户可以删除，确认删除？', '删除账户', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteAccount(row.id, row.version)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 查看账户流水。 */
async function openEntries(raw: unknown, page = 1) {
  const row = raw as Account
  entryAccount.value = row
  entryPage.value = page
  try {
    const data = await fetchAccountEntries(row.id, page, 20)
    entryRows.value = data.items
    entryTotal.value = data.total
    entriesVisible.value = true
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 打开余额调整弹窗。 */
function openAdjust(raw: unknown) {
  const row = raw as Account
  adjustTarget.value = row
  Object.assign(adjustForm, { direction: 1, amount: '', occurredAt: new Date(), remark: '' })
  adjustVisible.value = true
}

/** 提交余额调整。 */
async function submitAdjust() {
  if (!adjustTarget.value) return
  if (!amountValid(adjustForm.amount)) {
    message.value = AMOUNT_RULE_HINT
    return
  }
  try {
    await createAdjustment(adjustTarget.value.id, {
      requestId: newRequestId(), direction: adjustForm.direction, amount: adjustForm.amount,
      occurredAt: toIso(adjustForm.occurredAt), remark: adjustForm.remark || null,
    })
    adjustVisible.value = false
    ElMessage.success('已保存调整')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

onMounted(load)

// 交易或导入入账后账户余额会变化，需要重新加载。
onUnmounted(financeRefresh.on(topic => {
  if (topic === 'accounts' || topic === 'transactions') void load()
}))
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <el-button type="primary" @click="openCreate">新增账户</el-button>
      <el-button :loading="busy" @click="load">刷新</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>
    <el-table :data="rows" size="small" empty-text="暂无账户，请先新增账户" v-loading="busy">
      <el-table-column prop="name" label="账户" min-width="110" />
      <el-table-column label="类型" width="84"><template #default="{ row: row }">{{ accountTypeLabel[row.accountType] }}</template></el-table-column>
      <el-table-column label="初始余额" min-width="96"><template #default="{ row: row }">{{ formatAmount(row.openingBalance) }}</template></el-table-column>
      <el-table-column label="当前余额" min-width="96"><template #default="{ row: row }">{{ formatAmount(row.currentBalance) }}</template></el-table-column>
      <el-table-column label="状态" width="74">
        <template #default="{ row: row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="90" show-overflow-tooltip />
      <el-table-column label="操作" width="215">
        <template #default="{ row: row }">
          <el-button link @click="openEntries(row)">流水</el-button>
          <el-button link @click="openAdjust(row)">调整</el-button>
          <el-button link @click="openEdit(row)">编辑</el-button>
          <el-button link @click="toggleStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑账户' : '新增账户'" width="520px">
      <el-form label-width="120px">
        <el-form-item label="账户名称"><el-input v-model="form.name" maxlength="64" /></el-form-item>
        <el-form-item label="账户类型">
          <el-select v-model="form.accountType" style="width: 100%">
            <el-option v-for="(label, value) in accountTypeLabel" :key="value" :label="label" :value="Number(value)" />
          </el-select>
        </el-form-item>
        <el-form-item label="初始余额"><el-input v-model="form.openingBalance" /></el-form-item>
        <el-form-item label="基准时间">
          <el-date-picker v-model="form.openingBalanceAt" type="datetime" :clearable="false" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitBusy" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="adjustVisible" title="余额调整" width="460px">
      <el-form label-width="96px">
        <el-form-item label="方向">
          <el-radio-group v-model="adjustForm.direction">
            <el-radio :value="0">增加</el-radio>
            <el-radio :value="1">减少</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="金额"><el-input v-model="adjustForm.amount" placeholder="例如 20.00" /></el-form-item>
        <el-form-item label="时间"><el-date-picker v-model="adjustForm.occurredAt" type="datetime" :clearable="false" style="width: 100%" /></el-form-item>
        <el-form-item label="原因"><el-input v-model="adjustForm.remark" maxlength="200" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" @click="submitAdjust">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="entriesVisible" :title="(entryAccount?.name ?? '') + ' 流水'" width="640px">
      <el-table :data="entryRows" size="small" empty-text="暂无流水">
        <el-table-column label="时间" min-width="160"><template #default="{ row: row }">{{ formatTime(row.occurredAt) }}</template></el-table-column>
        <el-table-column label="类型" width="90"><template #default="{ row: row }">{{ ['收入', '支出', '转账', '退款', '调整'][row.type] }}</template></el-table-column>
        <el-table-column label="方向" width="70"><template #default="{ row: row }">{{ row.direction === 0 ? '流入' : '流出' }}</template></el-table-column>
        <el-table-column label="金额" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
        <el-table-column prop="categoryName" label="分类" min-width="110" />
        <el-table-column prop="remark" label="备注" min-width="120" />
      </el-table>
      <el-pagination v-model:current-page="entryPage" :page-size="20" :total="entryTotal" layout="total, prev, pager, next" @current-change="(value: number) => entryAccount && openEntries(entryAccount, value)" />
    </el-dialog>
  </section>
</template>
