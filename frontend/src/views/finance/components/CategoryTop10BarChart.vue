<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Chart } from 'chart.js'
import { ElEmpty } from 'element-plus'
import type { CategoryShareStat } from '../../../api/finance'
import { formatAmount } from '../shared'
import { CHART_PALETTE, formatCategoryLabel, readChartThemeColors, safeCreateChart } from './chartSetup'

const props = defineProps<{
  items: CategoryShareStat[]
}>()

const emit = defineEmits<{
  (e: 'select-category', categoryId: string): void
}>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'bar'> | null = null

function renderChart() {
  chart?.destroy()
  chart = null
  if (props.items.length === 0) return

  const theme = readChartThemeColors()
  const labels = props.items.map((item, idx) => `${idx + 1}. ${formatCategoryLabel(item)}`)
  const data = props.items.map(item => Number(item.amount) || 0)

  chart = safeCreateChart(canvasRef.value, {
    type: 'bar',
    data: {
      labels,
      datasets: [
        {
          label: '支出金额',
          data,
          backgroundColor: props.items.map((_, idx) => CHART_PALETTE[idx % CHART_PALETTE.length]),
          borderRadius: 6,
          barThickness: 18,
        },
      ],
    },
    options: {
      indexAxis: 'y',
      responsive: true,
      maintainAspectRatio: false,
      onClick: (_event, elements) => {
        const idx = elements[0]?.index
        if (idx !== undefined && props.items[idx]) {
          emit('select-category', props.items[idx].categoryId)
        }
      },
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            label: ctx => {
              const item = props.items[ctx.dataIndex]
              const pct = ((Number(item?.ratio) || 0) * 100).toFixed(1)
              return `¥${formatAmount(item?.amount ?? '0.00')} (${pct}%)`
            },
          },
        },
      },
      scales: {
        x: {
          beginAtZero: true,
          ticks: {
            color: theme.text,
            callback: val => `¥${val}`,
          },
          grid: { color: theme.grid },
        },
        y: {
          ticks: { color: theme.textPrimary },
          grid: { display: false },
        },
      },
    },
  })
}

watch(
  () => props.items,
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
        <h3>支出分类 TOP10</h3>
        <p class="muted">横向条形图 · 按消费金额降序（点击柱条下钻）</p>
      </div>
    </div>

    <el-empty v-if="items.length === 0" description="所选区间内暂无支出记录" :image-size="60" />

    <div v-else class="hbar-canvas-wrap" :style="{ height: `${Math.max(220, items.length * 32 + 40)}px` }">
      <canvas ref="canvasRef" role="img" aria-label="支出分类 TOP10 横向条形图" />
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
.hbar-canvas-wrap {
  position: relative;
  width: 100%;
  cursor: pointer;
}
</style>
