<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import {
  ElButton, ElCascader, ElCheckbox, ElDatePicker, ElDialog, ElForm, ElFormItem,
  ElInput, ElMessage, ElOption, ElRadioButton, ElRadioGroup, ElSelect,
} from 'element-plus'
import {
  createTransaction,
  createTransfer,
  updateTransaction,
  type Account,
  type CategoryNode,
  type Channel,
  type Transaction,
} from '../../../api/finance'
import { errorText, toIso } from '../shared'

const props = defineProps<{
  visible: boolean
  editing: Transaction | null
  accounts: Account[]
  channels: Channel[]
  categories: CategoryNode[]
  defaultAccountId?: string
}>()

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void
  (e: 'saved'): void
}>()

const saving = ref(false)
const keepAdding = ref(false)
const error = ref('')
const lastWalletId = ref('')
const cascaderRef = ref<InstanceType<typeof ElCascader> | null>(null)
const lastChannelId = ref('')

const form = reactive({
  type: 1 as 0 | 1 | 2,
  amount: '',
  occurredAt: new Date(),
  accountId: '',
  fromAccountId: '',
  toAccountId: '',
  channelId: '',
  categoryId: '',
  merchant: '',
  remark: '',
})

const enabledAccounts = computed(() => props.accounts.filter(a => a.status === 1))
const enabledChannels = computed(() => props.channels.filter(c => c.status === 1))
const categoryTree = computed(() => {
  if (form.type !== 0 && form.type !== 1) return []
  return props.categories
    .filter(c => c.type === form.type && c.status === 1)
    .map(parent => ({
      id: parent.id,
      name: parent.name,
      children: (parent.children ?? []).filter(ch => ch.status === 1).map(ch => ({ id: ch.id, name: ch.name })),
    }))
})

watch(() => props.visible, open => {
  if (!open) return
  error.value = ''
  if (props.editing) {
    const row = props.editing
    form.type = (row.type === 0 || row.type === 1 || row.type === 2 ? row.type : 1) as 0 | 1 | 2
    form.amount = row.amount
    form.occurredAt = new Date(row.occurredAt)
    form.accountId = row.type === 0 ? (row.toAccountId ?? '') : (row.fromAccountId ?? '')
    form.fromAccountId = row.fromAccountId ?? ''
    form.toAccountId = row.toAccountId ?? ''
    form.channelId = row.channelId ?? ''
    form.categoryId = row.categoryId ?? ''
    form.merchant = row.merchant ?? ''
    form.remark = row.remark ?? ''
    return
  }
  form.type = 1
  form.amount = ''
  form.occurredAt = new Date()
  const fallbackWallet = props.defaultAccountId || lastWalletId.value || enabledAccounts.value[0]?.id || ''
  form.accountId = fallbackWallet
  form.fromAccountId = fallbackWallet
  form.toAccountId = enabledAccounts.value.find(a => a.id !== fallbackWallet)?.id || ''
  form.channelId = lastChannelId.value || enabledChannels.value[0]?.id || ''
  form.categoryId = ''
  form.merchant = ''
  form.remark = ''
})

function onTypeChange() {
  form.categoryId = ''
  error.value = ''
}

function onCategoryChange(val: unknown) {
  if (!val) return
  const selectedId = String(val)
  const isParentWithChildren = categoryTree.value.some(
    node => node.id === selectedId && Array.isArray(node.children) && node.children.length > 0,
  )
  if (!isParentWithChildren) {
    cascaderRef.value?.togglePopperVisible(false)
  }
}

function nextRequestId() {
  return `rec-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}

async function submit() {
  error.value = ''
  const amt = Number(form.amount)
  if (!Number.isFinite(amt) || amt <= 0 || amt > 999999.99) {
    error.value = '请输入 0.01 至 999999.99 之间的合法金额'
    return
  }
  if (!form.occurredAt) {
    error.value = '请选择交易时间'
    return
  }
  if (form.type === 2) {
    if (!form.fromAccountId || !form.toAccountId) {
      error.value = '请选择转出钱包与转入钱包'
      return
    }
    if (form.fromAccountId === form.toAccountId) {
      error.value = '转出钱包与转入钱包不能相同'
      return
    }
  } else {
    if (!form.accountId || !form.channelId || !form.categoryId) {
      error.value = '请选择钱包、支付渠道和分类'
      return
    }
  }

  saving.value = true
  try {
    const occurredAt = toIso(form.occurredAt)
    if (props.editing) {
      await updateTransaction(props.editing.id, {
        version: props.editing.version,
        type: form.type,
        amount: amt.toFixed(2),
        categoryId: form.type === 2 ? null : form.categoryId,
        fromAccountId: form.type === 0 ? null : (form.type === 2 ? form.fromAccountId : form.accountId),
        toAccountId: form.type === 1 ? null : (form.type === 2 ? form.toAccountId : form.accountId),
        channelId: form.type === 2 ? null : form.channelId,
        occurredAt,
        merchant: form.type === 2 ? null : (form.merchant.trim() || null),
        remark: form.remark.trim() || null,
      })
      ElMessage.success('流水已更新')
      emit('saved')
      emit('update:visible', false)
      return
    }

    if (form.type === 2) {
      await createTransfer({
        requestId: nextRequestId(),
        amount: amt.toFixed(2),
        fromAccountId: form.fromAccountId,
        toAccountId: form.toAccountId,
        occurredAt,
        remark: form.remark.trim() || null,
      })
    } else {
      lastWalletId.value = form.accountId
      lastChannelId.value = form.channelId
      await createTransaction({
        requestId: nextRequestId(),
        type: form.type,
        amount: amt.toFixed(2),
        categoryId: form.categoryId,
        accountId: form.accountId,
        channelId: form.channelId,
        occurredAt,
        merchant: form.merchant.trim() || null,
        remark: form.remark.trim() || null,
      })
    }
    ElMessage.success(form.type === 2 ? '已记录钱包互转（不计收支）' : '已记账')
    emit('saved')
    if (keepAdding.value) {
      form.amount = ''
      form.merchant = ''
      form.remark = ''
      form.occurredAt = new Date()
    } else {
      emit('update:visible', false)
    }
  } catch (err) {
    error.value = errorText(err)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="visible"
    :title="editing ? '修改流水' : '记一笔'"
    width="480px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:visible', val)"
  >
    <el-radio-group v-model="form.type" style="margin-bottom: 16px; width: 100%" @change="onTypeChange">
      <el-radio-button :value="1">支出</el-radio-button>
      <el-radio-button :value="0">收入</el-radio-button>
      <el-radio-button :value="2">钱包互转（不计收支）</el-radio-button>
    </el-radio-group>

    <el-form label-width="88px" @submit.prevent="submit">
      <el-form-item label="金额" required>
        <el-input v-model="form.amount" placeholder="0.00" clearable />
      </el-form-item>

      <template v-if="form.type === 2">
        <el-form-item label="转出钱包" required>
          <el-select v-model="form.fromAccountId" placeholder="选择转出钱包" style="width: 100%">
            <el-option v-for="a in enabledAccounts" :key="a.id" :label="a.name" :value="a.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="转入钱包" required>
          <el-select v-model="form.toAccountId" placeholder="选择转入钱包" style="width: 100%">
            <el-option v-for="a in enabledAccounts" :key="a.id" :label="a.name" :value="a.id" />
          </el-select>
        </el-form-item>
      </template>

      <template v-else>
        <el-form-item label="钱包" required>
          <el-select v-model="form.accountId" placeholder="选择资金钱包" style="width: 100%">
            <el-option v-for="a in enabledAccounts" :key="a.id" :label="a.name" :value="a.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="支付渠道" required>
          <el-select v-model="form.channelId" placeholder="选择支付渠道" style="width: 100%">
            <el-option v-for="c in enabledChannels" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型目录" required>
          <el-cascader
            ref="cascaderRef"
            v-model="form.categoryId"
            :options="categoryTree"
            :props="{ value: 'id', label: 'name', children: 'children', checkStrictly: true, emitPath: false }"
            popper-class="finance-cascader-popper"
            placeholder="选一级或展开选二级"
            filterable
            clearable
            style="width: 100%"
            @change="onCategoryChange"
          />
        </el-form-item>
      </template>

      <el-form-item label="时间" required>
        <el-date-picker
          v-model="form.occurredAt"
          type="datetime"
          :clearable="false"
          placeholder="选择发生时间"
          style="width: 100%"
        />
      </el-form-item>

      <el-form-item v-if="form.type !== 2" label="商户">
        <el-input v-model="form.merchant" maxlength="128" placeholder="非必填" clearable />
      </el-form-item>

      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="200" placeholder="非必填" clearable />
      </el-form-item>
    </el-form>

    <p v-if="error" class="finance-error" role="alert">{{ error }}</p>

    <template #footer>
      <div class="dialog-footer-bar">
        <el-checkbox v-if="!editing" v-model="keepAdding">保存并继续下一笔</el-checkbox>
        <span v-else />
        <div>
          <el-button @click="emit('update:visible', false)">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.dialog-footer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
</style>

<style>
.finance-cascader-popper {
  background: var(--el-bg-color-overlay) !important;
  opacity: 1 !important;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14) !important;
}

.finance-cascader-popper .el-cascader-panel,
.finance-cascader-popper .el-cascader-menu {
  background: var(--el-bg-color-overlay) !important;
}
</style>
