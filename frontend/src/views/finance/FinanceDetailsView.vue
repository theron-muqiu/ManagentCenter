<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElTabPane, ElTabs } from 'element-plus'
import BillDetailsSection from './BillDetailsSection.vue'
import AccountSection from './AccountSection.vue'
import ChannelSection from './ChannelSection.vue'
import CategorySection from './CategorySection.vue'
import RecycleBinSection from './RecycleBinSection.vue'

const route = useRoute()
const router = useRouter()
const openRecordNonce = ref(0)
const subTab = ref<'bills' | 'accounts' | 'channels' | 'categories' | 'recycle'>('bills')

const externalFilter = computed(() => {
  const month = typeof route.query.month === 'string' ? route.query.month : undefined
  const from = typeof route.query.from === 'string' ? route.query.from : undefined
  const to = typeof route.query.to === 'string' ? route.query.to : undefined
  const categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : undefined
  const accountId = typeof route.query.accountId === 'string' ? route.query.accountId : undefined
  if (!month && !from && !to && !categoryId && !accountId) return null
  return { month, from, to, categoryId, accountId, nonce: 1 }
})

onMounted(() => {
  if (route.query.quickRecord === '1') {
    subTab.value = 'bills'
    openRecordNonce.value += 1
    const nextQuery = { ...route.query }
    delete nextQuery.quickRecord
    void router.replace({ query: nextQuery })
  }
})
</script>

<template>
  <div class="finance-page">
    <div class="page-heading">
      <div>
        <h1>账单明细与配置</h1>
        <p class="page-subtitle">人工记一笔、钱包互转、多维筛选，以及钱包 / 支付渠道 / 二级分类维护</p>
      </div>
    </div>

    <el-tabs v-model="subTab">
      <el-tab-pane label="流水明细" name="bills" />
      <el-tab-pane label="钱包管理" name="accounts" />
      <el-tab-pane label="支付渠道" name="channels" />
      <el-tab-pane label="类型目录" name="categories" />
      <el-tab-pane label="回收站" name="recycle" />
    </el-tabs>

    <BillDetailsSection
      v-if="subTab === 'bills'"
      :external-filter="externalFilter"
      :open-record-nonce="openRecordNonce"
    />
    <AccountSection v-else-if="subTab === 'accounts'" />
    <ChannelSection v-else-if="subTab === 'channels'" />
    <CategorySection v-else-if="subTab === 'categories'" />
    <RecycleBinSection v-else-if="subTab === 'recycle'" />
  </div>
</template>
