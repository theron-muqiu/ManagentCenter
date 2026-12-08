<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Chart } from 'chart.js'
import { ElEmpty, ElRadioButton, ElRadioGroup } from 'element-plus'
import type { TrendSeriesPoint } from '../../../api/finance'
import { formatAmount } from '../shared'
import { readChartThemeColors, safeCreateChart } from './chartSetup'

const props = defineProps<{
  points: TrendSeriesPoint[]
  granularity: 'DAY' | 'WEEK' | 'MONTH' | 'YEAR'
}>()

const emit = defineEmits<{
  (e: 'change-granularity', value: 'DAY' | 'WEEK' | 'MONTH' | 'YEAR'): void
}>()

const mode = ref<'both' | 'expense' | 'income'>('both')
const canvasRef = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'line'> | null = null

function renderChart() {
  chart?.destroy()
  chart = null
  if (props.points.length === 0) return

  const theme = readChartThemeColors()
  const labels = props.points.map(p => p.label)
  const datasets = []

  if (mode.value !== 'income') {
    datasets.push({
      label: '支出',
      data: props.points.map(p => Number(p.expense) || 0),
      borderColor: '#ef4444',
      backgroundColor: 'rgba(239, 68, 68, 0.12)',
      fill: true,
      tension: 0.3,
      pointRadius: props.points.length <= 15 ? 4 : 2.5,
      pointHoverRadius: 6,
    })
  }
  if (mode.value !== 'expense') {
    datasets.push({
      label: '收入',
      data: props.points.map(p => Number(p.income) || 0),
      borderColor: '#10b981',
      backgroundColor: 'rgba(16, 185, 129, 0.12)',
      fill: true,
      tension: 0.3,
      pointRadius: props.points.length <= 15 ? 4 : 2.5,
      pointHoverRadius: 6,
    })
  }

  chart = safeCreateChart(canvasRef.value, {
    type: 'line',
    data: { labels, datasets },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: 'index', intersect: false },
      plugins: {
        legend: {
          position: 'top',
          align: 'end',
          labels: { color: theme.text, boxWidth: 12, usePointStyle: true },
        },
        tooltip: {
          callbacks: {
            title: items => {
              const idx = items[0]?.dataIndex ?? 0
              return props.points[idx]?.bucket ?? ''
            },
            label: ctx => `${ctx.dataset.label}: ¥${formatAmount(Number(ctx.parsed.y ?? 0).toFixed(2))}`,
            afterBody: items => {
              const idx = items[0]?.dataIndex
              if (idx === undefined) return []
              const pt = props.points[idx]
              return pt ? [`结余: ¥${formatAmount(pt.net)}`] : []
            },
          },
        },
      },
      scales: {
        x: {
          ticks: { color: theme.text, maxRotation: 0, autoSkip: true, maxTicksLimit: 10 },
          grid: { display: false },
        },
        y: {
          beginAtZero: true,
          ticks: {
            color: theme.text,
            callback: val => `¥${val}`,
          },
          grid: { color: theme.grid },
        },
      },
    },
  })
}

watch(
  () => [props.points, props.granularity, mode.value] as const,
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
  <section class="finance-panel trend-panel">
    <div class="trend-panel__header">
      <div>
        <h3>收支趋势折线图</h3>
        <p class="muted">钱包互转不计入收支曲线</p>
      </div>
      <div class="trend-panel__controls">
        <el-radio-group
          :model-value="granularity"
          size="small"
          @change="(val: string | number | boolean | undefined) => emit('change-granularity', String(val) as 'DAY' | 'WEEK' | 'MONTH' | 'YEAR')"
        >
          <el-radio-button value="DAY">按日</el-radio-button>
          <el-radio-button value="WEEK">按周</el-radio-button>
          <el-radio-button value="MONTH">按月</el-radio-button>
          <el-radio-button value="YEAR">按年</el-radio-button>
        </el-radio-group>
        <el-radio-group v-model="mode" size="small">
          <el-radio-button value="both">收支对比</el-radio-button>
          <el-radio-button value="expense">仅支出</el-radio-button>
          <el-radio-button value="income">仅收入</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <el-empty v-if="points.length === 0" description="所选区间内暂无收支数据" :image-size="60" />

    <div v-else class="trend-canvas-wrap">
      <canvas ref="canvasRef" role="img" aria-label="收支趋势折线图" />
    </div>
  </section>
</template>

<style scoped>
.trend-panel__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
}
.trend-panel__header h3 {
  margin: 0 0 2px;
  font-size: 16px;
}
.trend-panel__controls {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.trend-canvas-wrap {
  position: relative;
  height: 260px;
  width: 100%;
}
</style>
