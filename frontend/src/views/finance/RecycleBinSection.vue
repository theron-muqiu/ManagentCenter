<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton, ElMessage, ElMessageBox, ElPagination, ElTable, ElTableColumn } from 'element-plus'
import { fetchRecycleBin, restoreTransaction, transactionTypeLabel, type RecycleBinItem } from '../../api/finance'
import { errorText, formatAmount, formatTime } from './shared'

const rows = ref<RecycleBinItem[]>([])
const total = ref(0)
const page = ref(1)
const message = ref('')
const busy = ref(false)

/** 读取回收站。 */
async function load() {
  busy.value = true
  message.value = ''
  try {
    const data = await fetchRecycleBin(page.value, 20)
    rows.value = data.items
    total.value = data.total
  } catch (error) {
    message.value = errorText(error)
  } finally {
    busy.value = false
  }
}

/** 恢复交易，需二次确认。 */
async function restore(raw: unknown) {
  const row = raw as RecycleBinItem
  try {
    await ElMessageBox.confirm('恢复后该交易将重新计入余额与统计，确认恢复？', '恢复交易', { type: 'warning' })
  } catch {
    return
  }
  try {
    await restoreTransaction(row.id)
    ElMessage.success('已恢复')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

onMounted(load)
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <span class="finance-hint">已删除交易保留 30 天，到期由系统自动清除。</span>
      <el-button :loading="busy" @click="load">刷新</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>
    <el-table :data="rows" size="small" empty-text="回收站为空" v-loading="busy">
      <el-table-column prop="transactionNo" label="交易编号" min-width="150" />
      <el-table-column label="类型" width="90"><template #default="{ row: row }">{{ transactionTypeLabel[row.type] }}</template></el-table-column>
      <el-table-column label="金额" min-width="110"><template #default="{ row: row }">{{ formatAmount(row.amount) }}</template></el-table-column>
      <el-table-column prop="categoryName" label="分类" min-width="110" />
      <el-table-column prop="accountName" label="账户" min-width="110" />
      <el-table-column label="交易时间" min-width="160"><template #default="{ row: row }">{{ formatTime(row.occurredAt) }}</template></el-table-column>
      <el-table-column label="删除时间" min-width="160"><template #default="{ row: row }">{{ formatTime(row.deletedAt) }}</template></el-table-column>
      <el-table-column label="剩余天数" width="100"><template #default="{ row: row }">{{ row.remainingDays }} 天</template></el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row: row }"><el-button link type="primary" @click="restore(row)">恢复</el-button></template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="total, prev, pager, next" @current-change="load" />
  </section>
</template>
