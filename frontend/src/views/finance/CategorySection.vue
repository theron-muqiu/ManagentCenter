<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '../../stores/auth'
import { createLatestGuard } from './shared'
import {
  ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElMessage, ElMessageBox, ElOption, ElSelect,
  ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import {
  changeCategoryStatus, createCategory, deleteCategory, fetchCategories, sortCategories, updateCategory,
  type CategoryNode,
} from '../../api/finance'
import { errorText } from './shared'

const route = useRoute()
const router = useRouter()
/** 类型只允许收入/支出两类，其他值退回支出。 */
const type = ref(route.query.type === '0' || route.query.type === '1' ? Number(route.query.type) : 1)
const tree = ref<CategoryNode[]>([])
const busy = ref(false)
const message = ref('')
const dialogVisible = ref(false)
const editing = ref(false)
const form = reactive({ id: '', version: '', parentId: '0', name: '', sortOrder: 0 })

/** 旧响应防回盖：切换收支方向时旧结果不得覆盖新方向。 */
const latest = createLatestGuard()

const auth = useAuth()
watch(() => auth.can('menu:finance'), allowed => {
  if (!allowed) {
    tree.value = []
    message.value = '当前账号已无记账权限，请刷新权限或联系管理员'
  }
})

/** 读取分类树。 */
async function load() {
  const token = latest.pick()
  busy.value = true
  message.value = ''
  try {
    const data = await fetchCategories(type.value)
    if (!latest.isLatest(token)) return
    tree.value = data
  } catch (error) {
    message.value = errorText(error)
  } finally {
    busy.value = false
  }
}

/** 打开新增弹窗，可指定父分类。 */
function openCreate(parentId = '0') {
  editing.value = false
  Object.assign(form, { id: '', version: '', parentId, name: '', sortOrder: 0 })
  dialogVisible.value = true
}

/** 打开编辑弹窗。 */
function openEdit(raw: unknown) {
  const row = raw as CategoryNode
  editing.value = true
  Object.assign(form, { id: row.id, version: row.version, parentId: row.parentId, name: row.name, sortOrder: row.sortOrder })
  dialogVisible.value = true
}

/** 保存分类。 */
async function submit() {
  message.value = ''
  try {
    if (editing.value) {
      await updateCategory(form.id, { version: form.version, name: form.name, sortOrder: form.sortOrder })
    } else {
      await createCategory({ type: type.value, parentId: form.parentId, name: form.name, sortOrder: form.sortOrder })
    }
    dialogVisible.value = false
    ElMessage.success('已保存')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 启用或停用分类。 */
async function toggleStatus(raw: unknown) {
  const row = raw as CategoryNode
  try {
    await changeCategoryStatus(row.id, { version: row.version, status: row.status === 1 ? 0 : 1 })
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 删除未被引用的自定义分类。 */
async function remove(raw: unknown) {
  const row = raw as CategoryNode
  try {
    await ElMessageBox.confirm('仅未被交易引用的自定义分类可以删除，确认删除？', '删除分类', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteCategory(row.id, row.version)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 同级上移或下移，提交同级完整顺序。 */
async function move(raw: unknown, direction: -1 | 1) {
  const row = raw as CategoryNode
  const siblings = row.parentId === '0'
    ? tree.value
    : tree.value.find(node => node.id === row.parentId)?.children ?? []
  const index = siblings.findIndex(item => item.id === row.id)
  const target = index + direction
  if (index < 0 || target < 0 || target >= siblings.length) return
  const ids = siblings.map(item => item.id)
  const [moved] = ids.splice(index, 1)
  if (!moved) return
  ids.splice(target, 0, moved)
  try {
    await sortCategories({ type: type.value, parentId: row.parentId, orderedIds: ids })
    await load()
  } catch (error) {
    message.value = errorText(error)
  }
}

/** 切换收支方向并把类型写回 URL，刷新后保持同一视图。 */
async function switchType(value: number) {
  type.value = value
  const query: Record<string, string> = { ...(route.query as Record<string, string>) }
  if (value === 1) delete query.type
  else query.type = String(value)
  const changed = Object.keys(query).some(key => query[key] !== route.query[key])
    || Object.keys(route.query).some(key => query[key] === undefined)
  if (changed) void router.replace({ query })
  await load()
}

onMounted(load)
</script>

<template>
  <section class="finance-section">
    <header class="finance-toolbar">
      <el-select :model-value="type" style="width: 140px" @change="switchType">
        <el-option label="支出分类" :value="1" />
        <el-option label="收入分类" :value="0" />
      </el-select>
      <el-button type="primary" @click="openCreate('0')">新增一级分类</el-button>
      <el-button :loading="busy" @click="load">刷新</el-button>
    </header>
    <p v-if="message" class="finance-error" role="alert">{{ message }}</p>
    <el-table :data="tree" size="small" row-key="id" default-expand-all v-loading="busy" empty-text="暂无分类">
      <el-table-column prop="name" label="分类名称" min-width="200" />
      <el-table-column label="来源" width="100">
        <template #default="{ row: row }">
          <el-tag :type="row.isSystem === 1 ? 'info' : 'success'" size="small">{{ row.isSystem === 1 ? '系统预设' : '自定义' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row: row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="排序" width="70" prop="sortOrder" />
      <el-table-column label="操作" width="330" fixed="right">
        <template #default="{ row: row }">
          <el-button v-if="row.parentId === '0'" link @click="openCreate(row.id)">加子类</el-button>
          <el-button link @click="openEdit(row)">改名</el-button>
          <el-button link @click="toggleStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</el-button>
          <el-button link @click="move(row, -1)">上移</el-button>
          <el-button link @click="move(row, 1)">下移</el-button>
          <el-button link type="danger" :disabled="row.isSystem === 1" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editing ? '修改分类' : '新增分类'" width="460px">
      <el-form label-width="96px">
        <el-form-item label="分类名称"><el-input v-model="form.name" maxlength="64" /></el-form-item>
        <el-form-item label="排序值"><el-input v-model.number="form.sortOrder" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>
