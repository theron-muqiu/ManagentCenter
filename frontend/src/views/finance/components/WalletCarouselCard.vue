<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElButton, ElEmpty, ElIcon, ElTag } from 'element-plus'
import { ArrowLeft, ArrowRight, Wallet } from '@element-plus/icons-vue'
import { accountTypeLabel, type WalletStat } from '../../../api/finance'
import { formatAmount } from '../shared'

const props = defineProps<{
  wallets: WalletStat[]
  totalBalance: string
}>()

const emit = defineEmits<{
  (e: 'select-wallet', walletId: string): void
  (e: 'quick-record', walletId: string): void
}>()

const pageIndex = ref(0)
const pageSize = 3

const pageCount = computed(() => Math.max(1, Math.ceil(props.wallets.length / pageSize)))

const visibleWallets = computed(() => {
  const safePage = Math.min(pageIndex.value, pageCount.value - 1)
  const start = safePage * pageSize
  return props.wallets.slice(start, start + pageSize)
})

function prev() {
  pageIndex.value = pageIndex.value <= 0 ? pageCount.value - 1 : pageIndex.value - 1
}

function next() {
  pageIndex.value = pageIndex.value >= pageCount.value - 1 ? 0 : pageIndex.value + 1
}

function isNegative(val: string) {
  return Number(val) < 0
}
</script>

<template>
  <section class="finance-panel wallet-carousel">
    <div class="wallet-carousel__header">
      <div class="wallet-carousel__title">
        <el-icon><Wallet /></el-icon>
        <h3>我的钱包</h3>
        <el-tag size="small" effect="plain">
          净资产：
          <strong :class="{ 'amount-negative': isNegative(totalBalance) }">
            {{ isNegative(totalBalance) ? `-¥${formatAmount(totalBalance.slice(1))}` : `¥${formatAmount(totalBalance)}` }}
          </strong>
        </el-tag>
      </div>
      <div v-if="pageCount > 1" class="wallet-carousel__nav">
        <el-button circle size="small" :icon="ArrowLeft" aria-label="上一组钱包" @click="prev" />
        <span class="wallet-carousel__dots">
          <button
            v-for="idx in pageCount"
            :key="idx"
            type="button"
            class="wallet-carousel__dot"
            :class="{ 'is-active': idx - 1 === pageIndex }"
            :aria-label="`第 ${idx} 页`"
            @click="pageIndex = idx - 1"
          />
        </span>
        <el-button circle size="small" :icon="ArrowRight" aria-label="下一组钱包" @click="next" />
      </div>
    </div>

    <el-empty v-if="wallets.length === 0" description="暂无启用钱包，请先到配置区新增钱包" :image-size="60" />

    <div v-else class="wallet-carousel__grid">
      <article
        v-for="wallet in visibleWallets"
        :key="wallet.id"
        class="wallet-card"
        :style="{ borderTopColor: wallet.color || 'var(--el-color-primary)' }"
      >
        <div class="wallet-card__top">
          <div>
            <div class="wallet-card__name">{{ wallet.name }}</div>
            <span class="wallet-card__type">{{ accountTypeLabel[wallet.accountType] ?? '其他' }}</span>
          </div>
          <el-button link type="primary" size="small" @click="emit('quick-record', wallet.id)">记一笔</el-button>
        </div>

        <div class="wallet-card__balance tabular-num" :class="{ 'amount-negative': isNegative(wallet.balance) }">
          {{ isNegative(wallet.balance) ? `-¥${formatAmount(wallet.balance.slice(1))}` : `¥${formatAmount(wallet.balance)}` }}
        </div>

        <div class="wallet-card__flows">
          <span>区间支出 <strong>¥{{ formatAmount(wallet.periodExpense) }}</strong></span>
          <span>区间收入 <strong>¥{{ formatAmount(wallet.periodIncome) }}</strong></span>
        </div>

        <div class="wallet-card__footer">
          <el-button link size="small" @click="emit('select-wallet', wallet.id)">查看明细 →</el-button>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.wallet-carousel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.wallet-carousel__title {
  display: flex;
  align-items: center;
  gap: 8px;
}
.wallet-carousel__title h3 {
  margin: 0;
  font-size: 16px;
}
.wallet-carousel__nav {
  display: flex;
  align-items: center;
  gap: 8px;
}
.wallet-carousel__dots {
  display: inline-flex;
  gap: 6px;
}
.wallet-carousel__dot {
  width: 8px;
  height: 8px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: var(--el-border-color);
  cursor: pointer;
  transition: width 0.2s ease, background 0.2s ease;
}
.wallet-carousel__dot.is-active {
  width: 18px;
  background: var(--el-color-primary);
}
.wallet-carousel__grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}
.wallet-card {
  padding: 16px;
  border-radius: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-top: 3px solid var(--el-color-primary);
  background: var(--el-fill-color-blank);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.wallet-card__top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.wallet-card__name {
  font-weight: 600;
  font-size: 15px;
}
.wallet-card__type {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.wallet-card__balance {
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.02em;
}
.amount-negative {
  color: var(--el-color-danger);
}
.wallet-card__flows {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.wallet-card__footer {
  display: flex;
  justify-content: flex-end;
  border-top: 1px dashed var(--el-border-color-lighter);
  padding-top: 8px;
}
@media (max-width: 960px) {
  .wallet-carousel__grid {
    grid-template-columns: 1fr;
  }
}
</style>
