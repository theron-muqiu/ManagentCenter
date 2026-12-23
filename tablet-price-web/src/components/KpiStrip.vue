<script setup lang="ts">
defineProps<{
  totalMods: number
  tabletTypeCount: number
  highestPriceText: string
  highestModSub: string
  totalTiers: number
  pricedTabletCount: number
  syncTimeText: string
  syncDateText: string
}>()
</script>

<template>
  <section class="kpi-strip" aria-label="核心行情指标">
    <div class="kpi-card">
      <div class="kpi-label">收录单词缀</div>
      <div class="kpi-value tabular-nums">{{ totalMods }} 条</div>
      <div class="kpi-sub">覆盖 {{ tabletTypeCount }} 类石板前缀与后缀</div>
    </div>

    <div class="kpi-card">
      <div class="kpi-label">当前最贵单缀</div>
      <div class="kpi-value gold tabular-nums">{{ highestPriceText }}</div>
      <div class="kpi-sub">{{ highestModSub }}</div>
    </div>

    <div class="kpi-card">
      <div class="kpi-label">已同步分档</div>
      <div class="kpi-value green tabular-nums">{{ totalTiers }}</div>
      <div class="kpi-sub">覆盖 {{ pricedTabletCount }} 类已采集石板词缀分档</div>
    </div>

    <div class="kpi-card">
      <div class="kpi-label">最近同步时间</div>
      <div class="kpi-value tabular-nums">{{ syncTimeText }}</div>
      <div class="kpi-sub">{{ syncDateText }} · 单档采样 ≤ 10</div>
    </div>
  </section>
</template>

<style scoped>
.kpi-strip {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.kpi-card {
  padding: 16px;
  border-radius: var(--radius-card);
  background: var(--bg-surface-soft);
  border: 1px solid rgba(255, 255, 255, 0.1);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.kpi-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-muted);
}

.kpi-value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.25;
  color: var(--text-primary);
}

.kpi-value.gold {
  color: var(--accent-gold);
}

.kpi-value.green {
  color: var(--semantic-green);
}

.kpi-sub {
  font-size: 12px;
  color: var(--text-dim);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
