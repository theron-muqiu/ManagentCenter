<script setup lang="ts">
import { computed, ref } from 'vue'
import type { CurrencyUnit, FlattenedModRow } from '../types/tablet'
import {
  formatPrice,
  formatRollRange,
  getTierFloorPrice,
  getTierMedianPrice
} from '../utils/format'

const props = defineProps<{
  selected: FlattenedModRow | null
  currency: CurrencyUnit
}>()

const copied = ref(false)

async function copyModName() {
  if (!props.selected) return
  try {
    await navigator.clipboard.writeText(props.selected.description)
    copied.value = true
    setTimeout(() => {
      copied.value = false
    }, 1600)
  } catch {
    copied.value = false
  }
}

const posLabel = computed(() => {
  if (!props.selected) return '词缀'
  return props.selected.generationType === 'PREFIX' ? '前缀词缀' : '后缀词缀'
})

const refUnit = computed<CurrencyUnit>(() => {
  return props.currency === 'CHAOS' ? 'EXALTED' : 'CHAOS'
})

const refLabel = computed(() => {
  return props.currency === 'CHAOS' ? '崇高石参考' : '混沌石参考'
})

const floorText = computed(() => {
  return formatPrice(getTierFloorPrice(props.selected?.lowestRollPrice, props.currency), props.currency)
})

const medianText = computed(() => {
  return formatPrice(getTierMedianPrice(props.selected?.lowestRollPrice, props.currency), props.currency)
})

const refText = computed(() => {
  return formatPrice(getTierFloorPrice(props.selected?.lowestRollPrice, refUnit.value), refUnit.value)
})

const tiersWithWidths = computed(() => {
  const tiers = props.selected?.rollTiers ?? []
  if (tiers.length === 0) return []
  const values = tiers.map((t) => getTierFloorPrice(t, props.currency) ?? 0)
  const maxVal = Math.max(...values, 0.0001)

  return tiers.map((tier, idx) => {
    const val = getTierFloorPrice(tier, props.currency)
    const pct = val !== null && maxVal > 0 ? Math.max(12, Math.round((val / maxVal) * 100)) : 12
    const opacity = tiers.length === 1 ? 0.85 : 0.45 + (idx / Math.max(1, tiers.length - 1)) * 0.5
    return {
      tier,
      pct,
      opacity,
      floorText: formatPrice(val, props.currency),
      medianText: formatPrice(getTierMedianPrice(tier, props.currency), props.currency),
      rangeText: formatRollRange(tier)
    }
  })
})
</script>

<template>
  <aside class="inspector" aria-label="词缀分档详情">
    <template v-if="selected">
      <div class="insp-header">
        <span class="pos-badge">当前选中 · {{ posLabel }}</span>
        <button type="button" class="copy-btn" @click="copyModName">
          {{ copied ? '已复制' : '复制词缀名称' }}
        </button>
      </div>

      <h2 class="insp-title">{{ selected.description }}</h2>

      <div class="metrics-row">
        <div class="metric-box">
          <div class="metric-label">地板价</div>
          <div class="metric-val gold tabular-nums">{{ floorText }}</div>
        </div>
        <div class="metric-box">
          <div class="metric-label">中位价</div>
          <div class="metric-val tabular-nums">{{ medianText }}</div>
        </div>
        <div class="metric-box">
          <div class="metric-label">{{ refLabel }}</div>
          <div class="metric-val secondary tabular-nums">{{ refText }}</div>
        </div>
      </div>

      <div class="tier-chart-card">
        <div class="chart-head">
          <span class="chart-title">三档 Roll 地板价对比</span>
          <span class="chart-sub">{{ selected.tabletName }} · {{ selected.name }}</span>
        </div>

        <div v-if="tiersWithWidths.length === 0" class="empty-tiers">
          暂无分档价格数据
        </div>

        <div v-else class="bar-list">
          <div v-for="item in tiersWithWidths" :key="item.tier.tierKey" class="bar-item">
            <div class="bar-info">
              <span class="bar-label">{{ item.tier.tierLabel }} ({{ item.rangeText }})</span>
              <span class="bar-price tabular-nums">{{ item.floorText }}</span>
            </div>
            <div class="bar-track">
              <div
                class="bar-fill"
                :style="{ width: `${item.pct}%`, opacity: item.opacity }"
              />
            </div>
          </div>
        </div>
      </div>

      <div class="detail-title">分档聚合明细（Roll Tiers）</div>

      <div class="tier-list">
        <div v-for="item in tiersWithWidths" :key="item.tier.tierKey" class="tier-row">
          <span class="tier-name">{{ item.tier.tierLabel }} ({{ item.rangeText }})</span>
          <div class="tier-right">
            <span class="tier-sample">样本 {{ item.tier.sampleCount }}</span>
            <span class="tier-prices tabular-nums">
              地板 {{ item.floorText }} · 中位 {{ item.medianText }}
            </span>
          </div>
        </div>
      </div>
    </template>

    <div v-else class="insp-empty">
      请点击左侧列表中的任意词缀查看分档明细
    </div>
  </aside>
</template>

<style scoped>
.inspector {
  width: 396px;
  flex-shrink: 0;
  padding: 20px;
  border-radius: var(--radius-card);
  background: var(--bg-inspector);
  border: 1px solid rgba(255, 255, 255, 0.14);
  display: flex;
  flex-direction: column;
  gap: 16px;
  align-self: flex-start;
}

.insp-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.pos-badge {
  height: 24px;
  padding: 0 8px;
  border-radius: var(--radius-sm);
  background: var(--accent-gold-bg);
  border: 1px solid rgba(232, 194, 104, 0.35);
  color: var(--accent-gold);
  font-size: 11px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
}

.copy-btn {
  height: 28px;
  padding: 0 10px;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.14);
  font-size: 12px;
  color: var(--text-secondary);
}

.copy-btn:hover {
  background: rgba(255, 255, 255, 0.09);
  color: var(--text-primary);
}

.insp-title {
  font-size: 16px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-primary);
}

.metrics-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.metric-box {
  padding: 10px;
  border-radius: var(--radius-lg);
  background: var(--bg-surface-soft);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.metric-label {
  font-size: 11px;
  color: var(--text-muted);
}

.metric-val {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}

.metric-val.gold {
  color: var(--accent-gold);
}

.metric-val.secondary {
  color: var(--text-secondary);
}

.tier-chart-card {
  padding: 14px;
  border-radius: var(--radius-lg);
  background: var(--bg-nav);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.chart-title {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
}

.chart-sub {
  font-size: 11px;
  color: var(--text-dim);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.bar-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.bar-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.bar-info {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.bar-label {
  font-size: 11px;
  color: var(--text-muted);
}

.bar-price {
  font-size: 12px;
  font-weight: 700;
  color: var(--accent-gold);
}

.bar-track {
  width: 100%;
  height: 6px;
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.06);
  overflow: hidden;
}

.bar-fill {
  height: 100%;
  border-radius: 3px;
  background: var(--accent-gold);
  transition: width 0.2s ease;
}

.detail-title {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
}

.tier-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.tier-row {
  min-height: 44px;
  padding: 0 12px;
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tier-name {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-primary);
  white-space: nowrap;
}

.tier-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tier-sample {
  font-size: 11px;
  color: var(--text-dim);
  white-space: nowrap;
}

.tier-prices {
  font-size: 12px;
  font-weight: 500;
  color: var(--accent-gold);
  white-space: nowrap;
}

.empty-tiers,
.insp-empty {
  padding: 24px 0;
  text-align: center;
  font-size: 12px;
  color: var(--text-dim);
}
</style>
