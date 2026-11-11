<script setup lang="ts">
import { ref } from 'vue'
import { ElTabPane, ElTabs } from 'element-plus'
import DashboardSection from './DashboardSection.vue'
import TransactionSection from './TransactionSection.vue'
import AccountSection from './AccountSection.vue'
import CategorySection from './CategorySection.vue'
import BudgetSection from './BudgetSection.vue'
import ReportSection from './ReportSection.vue'
import RecycleBinSection from './RecycleBinSection.vue'

const tab = ref('dashboard')
</script>

<template>
  <div class="finance-page">
    <div class="page-heading">
      <div>
        <h1>记账管理</h1>
        <p class="muted">记录收支、管理账户与预算，并按月份核对财务状况。</p>
      </div>
    </div>
    <el-tabs v-model="tab" class="finance-tabs">
      <el-tab-pane label="财务总览" name="dashboard"><DashboardSection /></el-tab-pane>
      <el-tab-pane label="交易记录" name="transactions"><TransactionSection /></el-tab-pane>
      <el-tab-pane label="账户管理" name="accounts"><AccountSection /></el-tab-pane>
      <el-tab-pane label="分类管理" name="categories"><CategorySection /></el-tab-pane>
      <el-tab-pane label="预算管理" name="budgets"><BudgetSection /></el-tab-pane>
      <el-tab-pane label="财务分析" name="reports"><ReportSection /></el-tab-pane>
      <el-tab-pane label="回收站" name="recycle"><RecycleBinSection /></el-tab-pane>
    </el-tabs>
  </div>
</template>
