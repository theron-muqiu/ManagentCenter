<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Chart } from 'chart.js'
import { ElEmpty } from 'element-plus'
import type { CategoryShareStat } from '../../../api/finance'
import { formatAmount } from '../shared'
import { CHART_PALETTE, formatCategoryLabel, readChartThemeColors, safeCreateChart } from './chartSetup'

const props = defineProps<{
  items: CategoryShareStat[]
  totalExpense: string
}>()

const emit = defineEmits<{
  (e: 'select-category', categoryId: string): void
}>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'doughnut'> | null = null

function renderChart() {
  chart?.destroy()
  chart = null
  const validItems = props.items.filter(item => (Number(item.amount) || 0) > 0)
  if (validItems.length === 0) return

  const theme = readChartThemeColors()
  const total = validItems.reduce((acc, cur) => acc + (Number(cur.amount) || 0), 0)

  chart = safeCreateChart(canvasRef.value, {
    type: 'doughnut',
    data: {
      labels: validItems.map(item => {
        const pct = total > 0 ? (((Number(item.amount) || 0) / total) * 100).toFixed(1) : '0.0'
        return `${formatCategoryLabel(item)} (${pct}%)`
      }),
      datasets: [
        {
          data: validItems.map(item => Number(item.amount) || 0),
          backgroundColor: validItems.map((_, idx) => CHART_PALETTE[idx % CHART_PALETTE.length]),
          borderWidth: 2,
          borderColor: theme.surface,
          hoverOffset: 8,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: '60%',
      onClick: (_event, elements) => {
        const idx = elements[0]?.index
        if (idx !== undefined && validItems[idx]) {
          emit('select-category', validItems[idx].categoryId)
        }
      },
      plugins: {
        legend: {
          position: 'right',
          labels: {
            color: theme.textPrimary,
            boxWidth: 10,
            usePointStyle: true,
            padding: 12,
          },
        },
        tooltip: {
          callbacks: {
            label: ctx => {
              const item = validItems[ctx.dataIndex]
              const val = Number(ctx.parsed) || 0
              const pct = total > 0 ? ((val / total) * 100).toFixed(1) : '0.0'
              return `${formatCategoryLabel(item)}: ¥${formatAmount(item.amount)} (${pct}%)`
            },
          },
        },
      },
    },
  })
}

watch(
  () => [props.items, props.totalExpense] as const,
  async () => {
    await nextTick()
    renderChart()
  },
  { deep: true },
)

onMounted(renderChart)
onBeforeUnmount(() => {
  chart?.destroy()
  chart = null
})
</script>

<template>
  <section class="finance-panel chart-card">
    <div class="chart-card__header">
      <div>
        <h3>支出分类全类型占比</h3>
        <p class="muted">全部分类饼图 · 总支出 ¥{{ formatAmount(totalExpense) }}（点击扇区下钻）</p>
      </div>
    </div>

    <el-empty v-if="items.length === 0" description="所选区间内暂无支出记录" :image-size="60" />

    <div v-else class="pie-canvas-wrap">
      <canvas ref="canvasRef" role="img" aria-label="支出分类全类型饼图" />
    </div>
  </section>
</template>

<style scoped>
.chart-card__header {
  margin-bottom: 12px;
}
.chart-card__header h3 {
  margin: 0 0 2px;
  font-size: 16px;
}
.pie-canvas-wrap {
  position: relative;
  height: 260px;
  width: 100%;
  cursor: pointer;
}
</style>
