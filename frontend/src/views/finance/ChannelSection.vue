<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import {
  ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElInputNumber,
  ElMessage, ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  changeChannelStatus,
  createChannel,
  fetchChannels,
  updateChannel,
  type Channel,
} from '../../api/finance'
import { useAuth } from '../../stores/auth'
import { createLatestGuard, errorText } from './shared'

const emit = defineEmits<{ (e: 'changed'): void }>()

const auth = useAuth()
const guard = createLatestGuard()
const loading = ref(false)
const saving = ref(false)
const message = ref('')
const items = ref<Channel[]>([])

const dialogVisible = ref(false)
const editing = ref<Channel | null>(null)
const form = reactive({ name: '', icon: '', color: '#3B82F6', sortOrder: 10 })

async function load() {
  if (!auth.can('menu:finance')) {
    items.value = []
    return
  }
    const ticket = guard.pick()
    loading.value = true
    message.value = ''
    try {
      const data = await fetchChannels()
      if (!guard.isLatest(ticket)) return
      items.value = data
    } catch (err) {
      if (!guard.isLatest(ticket)) return
      message.value = errorText(err)
  } finally {
    if (guard.isLatest(ticket)) loading.value = false
  }
}

watch(() => auth.can('menu:finance'), can => {
  if (!can) {
    items.value = []
    return
  }
  load()
})

onMounted(load)

function openCreate() {
  editing.value = null
  form.name = ''
  form.icon = ''
  form.color = '#3B82F6'
  form.sortOrder = (items.value.length + 1) * 10
  dialogVisible.value = true
}

function openEdit(row: Channel) {
  editing.value = row
  form.name = row.name
  form.icon = row.icon ?? ''
  form.color = row.color ?? '#3B82F6'
  form.sortOrder = row.sortOrder
  dialogVisible.value = true
}

async function submit() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入支付渠道名称')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateChannel(editing.value.id, {
        name: form.name.trim(),
        icon: form.icon.trim() || null,
        color: form.color.trim() || null,
        sortOrder: form.sortOrder,
        version: editing.value.version,
      })
      ElMessage.success('支付渠道已更新')
    } else {
      await createChannel({
        name: form.name.trim(),
        icon: form.icon.trim() || null,
        color: form.color.trim() || null,
        sortOrder: form.sortOrder,
      })
      ElMessage.success('支付渠道已新增')
    }
    dialogVisible.value = false
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(errorText(err))
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: Channel) {
  try {
    await changeChannelStatus(row.id, { version: row.version, status: row.status === 1 ? 0 : 1 })
    ElMessage.success(row.status === 1 ? '已停用' : '已启用')
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(errorText(err))
  }
}
</script>

<template>
  <section class="finance-panel">
    <div class="section-header">
      <div>
        <h3>支付渠道</h3>
        <p class="muted">独立于钱包的支付通道（如微信、支付宝、线下）</p>
      </div>
      <el-button type="primary" @click="openCreate">新增渠道</el-button>
    </div>

    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>

    <el-table v-loading="loading" :data="items" stripe>
      <el-table-column prop="name" label="渠道名称" min-width="140">
        <template #default="{ row }">
          <span>{{ row.name }}</span>
          <el-tag v-if="row.isSystem" size="small" effect="plain" style="margin-left: 8px">预置</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="90" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" align="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openEdit(row as Channel)">编辑</el-button>
          <el-button link size="small" @click="toggleStatus(row as Channel)">
            {{ row.status === 1 ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑支付渠道' : '新增支付渠道'" width="400px" destroy-on-close>
      <el-form label-width="96px" @submit.prevent="submit">
        <el-form-item label="渠道名称" required>
          <el-input v-model="form.name" maxlength="32" placeholder="如：微信、支付宝、线下" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.section-header h3 {
  margin: 0 0 2px;
  font-size: 16px;
}
</style>
