<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ElButton } from 'element-plus'
import { List, Plus } from '@element-plus/icons-vue'
import SpendingStatsSection from './SpendingStatsSection.vue'

const router = useRouter()

function goDetails(filter?: { from?: string; to?: string; categoryId?: string; accountId?: string }) {
  const query: Record<string, string> = {}
  if (filter?.from) query.from = filter.from
  if (filter?.to) query.to = filter.to
  if (filter?.categoryId) query.categoryId = filter.categoryId
  if (filter?.accountId) query.accountId = filter.accountId
  void router.push({ path: '/finance/details', query })
}

function goQuickRecord() {
  void router.push({ path: '/finance/details', query: { quickRecord: '1' } })
}
</script>

<template>
  <div class="finance-page">
    <div class="page-heading">
      <div>
        <h1>花销统计</h1>
        <p class="page-subtitle">多钱包走马灯、收支趋势折线图、支出分类分布与高额消费排行</p>
      </div>
      <div class="finance-toolbar">
        <el-button type="primary" :icon="Plus" @click="goQuickRecord">记一笔</el-button>
        <el-button :icon="List" @click="router.push('/finance/details')">账单明细</el-button>
      </div>
    </div>

    <SpendingStatsSection @go-details="goDetails" />
  </div>
</template>
