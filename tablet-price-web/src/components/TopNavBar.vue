<script setup lang="ts">
import type { CurrencyUnit } from '../types/tablet'

defineProps<{
  currency: CurrencyUnit
}>()

const emit = defineEmits<{
  'update:currency': [value: CurrencyUnit]
}>()

const units: Array<{ value: CurrencyUnit; label: string }> = [
  { value: 'DIVINE', label: '神圣石 (D)' },
  { value: 'EXALTED', label: '崇高石 (E)' },
  { value: 'CHAOS', label: '混沌石 (C)' }
]
</script>

<template>
  <header class="top-nav">
    <div class="nav-left">
      <div class="brand-icon" aria-hidden="true">
        <svg width="28" height="28" viewBox="0 0 28 28" fill="none" xmlns="http://www.w3.org/2000/svg">
          <rect x="2" y="2" width="24" height="24" rx="6" fill="#E8C268" fill-opacity="0.14" stroke="#E8C268" stroke-width="1.5" />
          <path d="M14 7L20 14L14 21L8 14L14 7Z" stroke="#E8C268" stroke-width="1.5" fill="#E8C268" fill-opacity="0.25" />
        </svg>
      </div>
      <span class="brand-title">石板行情 · 单缀查价</span>
      <span class="public-badge">公开市集参考</span>
    </div>

    <div class="nav-right">
      <div class="league-pill">
        <span class="live-dot" />
        <span class="league-label">当前赛季：瓦尔克拉斯征服者</span>
      </div>

      <div class="currency-switch" role="group" aria-label="计价单位切换">
        <button
          v-for="u in units"
          :key="u.value"
          type="button"
          class="unit-btn"
          :class="{ active: currency === u.value }"
          @click="emit('update:currency', u.value)"
        >
          {{ u.label }}
        </button>
      </div>
    </div>
  </header>
</template>

<style scoped>
.top-nav {
  width: 100%;
  height: 64px;
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: var(--bg-nav);
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.nav-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-icon {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.brand-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.public-badge {
  height: 22px;
  padding: 0 8px;
  display: inline-flex;
  align-items: center;
  border-radius: var(--radius-sm);
  background: var(--accent-gold-bg);
  border: 1px solid rgba(232, 194, 104, 0.35);
  color: var(--accent-gold);
  font-size: 11px;
  font-weight: 500;
}

.nav-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.league-pill {
  height: 32px;
  padding: 0 12px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid var(--border-default);
}

.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--semantic-green);
}

.league-label {
  font-size: 12px;
  color: var(--text-muted);
}

.currency-switch {
  height: 32px;
  padding: 4px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid var(--border-default);
}

.unit-btn {
  height: 24px;
  padding: 0 10px;
  border-radius: var(--radius-md);
  font-size: 12px;
  font-weight: 500;
  color: var(--text-muted);
  transition: background-color 0.15s ease, color 0.15s ease;
}

.unit-btn:hover {
  color: var(--text-primary);
}

.unit-btn.active {
  background: var(--accent-gold);
  color: #0f0e0e;
  font-weight: 600;
}
</style>
