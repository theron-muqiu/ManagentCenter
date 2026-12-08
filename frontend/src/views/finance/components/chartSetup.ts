import {
  ArcElement,
  BarController,
  BarElement,
  CategoryScale,
  Chart,
  DoughnutController,
  Filler,
  Legend,
  LineController,
  LineElement,
  LinearScale,
  PointElement,
  Tooltip,
  type ChartConfiguration,
  type ChartType,
} from 'chart.js'
import type { CategoryShareStat } from '../../../api/finance'

Chart.register(
  LineController,
  LineElement,
  PointElement,
  BarController,
  BarElement,
  DoughnutController,
  ArcElement,
  CategoryScale,
  LinearScale,
  Tooltip,
  Legend,
  Filler,
)

export const CHART_PALETTE = [
  '#3B82F6', '#EF4444', '#10B981', '#F59E0B', '#8B5CF6',
  '#EC4899', '#06B6D4', '#84CC16', '#F97316', '#6366F1',
  '#14B8A6', '#E11D48', '#0EA5E9', '#A855F7', '#22C55E',
]

export function formatCategoryLabel(item: Pick<CategoryShareStat, 'categoryName' | 'parentCategoryName'>): string {
  return item.parentCategoryName ? `${item.parentCategoryName} / ${item.categoryName}` : item.categoryName
}

export function readChartThemeColors() {
  if (typeof window === 'undefined' || typeof getComputedStyle !== 'function') {
    return {
      text: '#64748b',
      textPrimary: '#0f172a',
      grid: 'rgba(148, 163, 184, 0.22)',
      surface: '#1e293b',
    }
  }
  const style = getComputedStyle(document.documentElement)
  const text = style.getPropertyValue('--el-text-color-secondary').trim() || '#64748b'
  const textPrimary = style.getPropertyValue('--el-text-color-primary').trim() || '#0f172a'
  const grid = style.getPropertyValue('--el-border-color-lighter').trim() || 'rgba(148, 163, 184, 0.22)'
  const surface = style.getPropertyValue('--el-bg-color-overlay').trim() || '#1e293b'
  return { text, textPrimary, grid, surface }
}

export function safeCreateChart<TType extends ChartType>(
  canvas: HTMLCanvasElement | null,
  config: ChartConfiguration<TType>,
): Chart<TType> | null {
  if (!canvas) return null
  const ctx = canvas.getContext('2d')
  if (!ctx) return null
  return new Chart(ctx, config)
}
