<script setup lang="ts">
import { computed } from 'vue'
import type { CurrencyUnit, FlattenedModRow, SortMode } from '../types/tablet'
import { formatPrice, getTierFloorPrice, getTierMedianPrice } from '../utils/format'

const props = defineProps<{
  rows: FlattenedModRow[]
  totalCount: number
  currentPage: number
  pageSize: number
  selectedRowId: string | null
  currency: CurrencyUnit
  sortMode: SortMode
}>()

const emit = defineEmits<{
  select: [row: FlattenedModRow]
  'update:currentPage': [page: number]
}>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.totalCount / props.pageSize)))

const rangeText = computed(() => {
  if (props.totalCount === 0) return '暂无匹配词缀'
  const start = (props.currentPage - 1) * props.pageSize + 1
  const end = Math.min(props.totalCount, props.currentPage * props.pageSize)
  return `显示第 ${start} – ${end} 条，共 ${props.totalCount} 条单词缀行情`
})

const pageButtons = computed(() => {
  const total = totalPages.value
  const cur = props.currentPage
  if (total <= 7) {
    return Array.from({ length: total }, (_, i) => i + 1)
  }
  const list: Array<number | '...'> = [1]
  if (cur > 3) list.push('...')
  for (let p = Math.max(2, cur - 1); p <= Math.min(total - 1, cur + 1); p++) {
    list.push(p)
  }
  if (cur < total - 2) list.push('...')
  list.push(total)
  return list
})

function formatFloor(row: FlattenedModRow): string {
  return formatPrice(getTierFloorPrice(row.lowestRollPrice, props.currency), props.currency)
}

function formatMedian(row: FlattenedModRow): string {
  return formatPrice(getTierMedianPrice(row.lowestRollPrice, props.currency), props.currency)
}

function getSampleCount(row: FlattenedModRow): string {
  if (!row.lowestRollPrice) return '—'
  return String(row.lowestRollPrice.sampleCount)
}

const floorHeaderLabel = computed(() => {
  if (props.sortMode === 'FLOOR_ASC') return '地板价 ↑'
  if (props.sortMode === 'FLOOR_DESC') return '地板价 ↓'
  return '地板价'
})

const medianHeaderLabel = computed(() => {
  return props.sortMode === 'MEDIAN_DESC' ? '中位价 ↓' : '中位价'
})
</script>

<template>
  <section class="table-panel" aria-label="石板单词缀价格列表">
    <div class="table-header">
      <div class="col-desc">词缀描述（单条）</div>
      <div class="col-type">石板类型</div>
      <div class="col-price">{{ floorHeaderLabel }}</div>
      <div class="col-price">{{ medianHeaderLabel }}</div>
      <div class="col-pos">词缀位置</div>
      <div class="col-sample">采样数</div>
    </div>

    <div v-if="rows.length === 0" class="empty-state">
      当前筛选条件下暂无已定价的单词缀记录
    </div>

    <div v-else class="table-body">
      <button
        v-for="row in rows"
        :key="row.rowId"
        type="button"
        class="table-row"
        :class="{ selected: row.rowId === selectedRowId }"
        @click="emit('select', row)"
      >
        <div class="col-desc row-desc" :title="row.description">
          {{ row.description }}
        </div>
        <div class="col-type">
          <span class="type-pill">{{ row.tabletName }}</span>
        </div>
        <div class="col-price floor-val tabular-nums">
          {{ formatFloor(row) }}
        </div>
        <div class="col-price median-val tabular-nums">
          {{ formatMedian(row) }}
        </div>
        <div class="col-pos">
          {{ row.generationType === 'PREFIX' ? '前缀' : '后缀' }}
        </div>
        <div class="col-sample tabular-nums">
          {{ getSampleCount(row) }}
        </div>
      </button>
    </div>

    <div class="table-footer">
      <span class="footer-summary">{{ rangeText }}</span>
      <div class="pagination">
        <button
          type="button"
          class="page-btn"
          :disabled="currentPage <= 1"
          @click="emit('update:currentPage', currentPage - 1)"
        >
          上一页
        </button>

        <template v-for="(item, idx) in pageButtons" :key="`${item}-${idx}`">
          <span v-if="item === '...'" class="page-ellipsis">...</span>
          <button
            v-else
            type="button"
            class="page-btn num tabular-nums"
            :class="{ active: item === currentPage }"
            @click="emit('update:currentPage', item)"
          >
            {{ item }}
          </button>
        </template>

        <button
          type="button"
          class="page-btn"
          :disabled="currentPage >= totalPages"
          @click="emit('update:currentPage', currentPage + 1)"
        >
          下一页
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.table-panel {
  flex: 1;
  min-width: 0;
  border-radius: var(--radius-card);
  background: var(--bg-table);
  border: 1px solid var(--border-default);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.table-header {
  height: 42px;
  padding: 0 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--bg-table-head);
  border-bottom: 1px solid var(--border-subtle);
  font-size: 12px;
  font-weight: 500;
  color: var(--text-muted);
}

.table-body {
  display: flex;
  flex-direction: column;
}

.table-row {
  width: 100%;
  height: 52px;
  padding: 0 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  text-align: left;
  background: var(--bg-table);
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  transition: background-color 0.12s ease;
}

.table-row:hover {
  background: #19191d;
}

.table-row.selected {
  background: var(--bg-row-selected);
  box-shadow: inset 0 0 0 1px rgba(232, 194, 104, 0.4);
}

.col-desc {
  flex: 1;
  min-width: 0;
}

.row-desc {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.table-row.selected .row-desc {
  color: var(--text-selected);
  font-weight: 500;
}

.col-type {
  width: 112px;
  display: flex;
  align-items: center;
}

.type-pill {
  height: 22px;
  padding: 0 8px;
  border-radius: var(--radius-sm);
  background: rgba(255, 255, 255, 0.06);
  color: var(--text-muted);
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  white-space: nowrap;
}

.col-price {
  width: 96px;
  text-align: right;
}

.floor-val {
  font-size: 14px;
  font-weight: 700;
  color: var(--accent-gold);
}

.median-val {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
}

.col-pos {
  width: 80px;
  text-align: right;
  font-size: 13px;
  color: var(--text-secondary);
}

.col-sample {
  width: 64px;
  text-align: right;
  font-size: 13px;
  color: var(--text-muted);
}

.empty-state {
  padding: 64px 24px;
  text-align: center;
  font-size: 13px;
  color: var(--text-dim);
}

.table-footer {
  height: 48px;
  padding: 0 16px;
  margin-top: auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: var(--bg-table-foot);
  border-top: 1px solid var(--border-subtle);
}

.footer-summary {
  font-size: 12px;
  color: var(--text-dim);
}

.pagination {
  display: flex;
  align-items: center;
  gap: 6px;
}

.page-btn {
  height: 26px;
  padding: 0 9px;
  border-radius: var(--radius-md);
  background: var(--bg-surface-soft);
  border: 1px solid var(--border-subtle);
  font-size: 12px;
  color: var(--text-muted);
}

.page-btn:hover:not(:disabled) {
  color: var(--text-primary);
  border-color: var(--border-default);
}

.page-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.page-btn.active {
  background: rgba(232, 194, 104, 0.18);
  border-color: rgba(232, 194, 104, 0.5);
  color: var(--accent-gold);
  font-weight: 700;
}

.page-ellipsis {
  font-size: 12px;
  color: var(--text-dim);
  padding: 0 4px;
}
</style>
