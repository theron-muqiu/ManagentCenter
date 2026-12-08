<script setup lang="ts">
import { computed } from 'vue'
import { ElTree, ElIcon } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { House, Grid, Folder } from '@element-plus/icons-vue'
import { useAuth } from '../stores/auth'
import type { Menu } from '../api/types'
import { pageInfo, expandFinanceMenus } from '../ui/navigation'
defineProps<{ collapsed?: boolean }>()
const auth = useAuth()
const route = useRoute()
const router = useRouter()
const expandedMenus = computed<Menu[]>(() => expandFinanceMenus(auth.identity?.menus ?? []))
const menus = computed<Menu[]>(() => [{ code: 'home', name: '工作台', routePath: '/', children: [] }, ...expandedMenus.value])
/** 递归查找路由对应的菜单编码：支持多层分组，避免深层叶节点不高亮。 */
function findMenuCode(items: Menu[], path: string): string | undefined {
  for (const item of items) {
    if (item.routePath === path && !item.children?.length) return item.code
    const found = item.children?.length ? findMenuCode(item.children, path) : undefined
    if (found) return found
  }
  return undefined
}

const currentKey = computed(() => route.path === '/'
  ? 'home'
  : findMenuCode(expandedMenus.value, route.path))
function navigate(node: Menu) { if (node.routePath) void router.push(node.routePath) }
</script>
<template>
  <router-link class="brand" to="/" aria-label="ManagentCenter 返回工作台">
    <span class="brand-mark"><Grid aria-hidden="true" /></span>
    <span v-if="!collapsed" class="brand-copy">
      <span class="brand-title">ManagentCenter</span>
      <span class="brand-sub">CONSOLE</span>
    </span>
  </router-link>
  <el-tree :data="menus" node-key="code" :props="{ label: 'name', children: 'children' }" :current-node-key="currentKey" :indent="collapsed ? 0 : 12" highlight-current default-expand-all class="navigation-tree" aria-label="管理导航" @node-click="navigate">
    <template #default="{ data }"><span class="navigation-node" :title="data.name"><el-icon><component :is="data.children.length ? Folder : pageInfo[data.routePath as keyof typeof pageInfo]?.icon || House" /></el-icon><span v-if="!collapsed">{{ data.name }}</span></span></template>
  </el-tree>
  <div v-if="!collapsed" class="sidebar-footer">
    <span>基础管理与账单平台</span>
    <span>v0.1</span>
  </div>
</template>
