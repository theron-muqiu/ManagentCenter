import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import SpendingStatsSection from './SpendingStatsSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchStatsPanel: vi.fn(),
  fetchAccounts: vi.fn(),
  fetchChannels: vi.fn(),
  fetchCategories: vi.fn(),
  createTransaction: vi.fn(),
  createTransfer: vi.fn(),
  updateTransaction: vi.fn(),
  transactionTypeLabel: { 0: '收入', 1: '支出', 2: '转账（不计收支）', 3: '退款', 4: '余额校准' },
  accountTypeLabel: { 0: '现金', 1: '银行卡', 2: '电子钱包', 3: '其他' },
}))

import { fetchAccounts, fetchCategories, fetchChannels, fetchStatsPanel } from '../../api/finance'

function makeRouter(query: Record<string, string> = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/finance/stats', component: { template: '<div />' } }],
  })
  router.push({ path: '/finance/stats', query })
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never,
    roleIds: [],
    permissionCodes: ['menu:finance'],
    menus: [],
    expiresAt: '2099-01-01T00:00:00Z',
  } as never
  vi.mocked(fetchAccounts).mockResolvedValue([])
  vi.mocked(fetchChannels).mockResolvedValue([])
  vi.mocked(fetchCategories).mockResolvedValue([])
  vi.mocked(fetchStatsPanel).mockResolvedValue({
    from: '2026-12-01',
    to: '2026-12-31',
    granularity: 'DAY',
    totalBalance: '-150.00',
    periodExpense: '1250.00',
    periodIncome: '8000.00',
    periodNet: '6750.00',
    wallets: [
      {
        id: '1', name: 'A银行卡', accountType: 1, icon: null, color: '#2563EB',
        balance: '-150.00', periodIncome: '0.00', periodExpense: '150.00',
        periodTransferIn: '0.00', periodTransferOut: '0.00',
      },
    ],
    trend: [
      { bucket: '2026-12-01', label: '12-01', expense: '150.00', income: '8000.00', net: '7850.00' },
    ],
    expenseTop10Categories: [
      { categoryId: '10', categoryName: '餐饮', parentCategoryName: null, amount: '800.00', ratio: '0.6400', count: 5 },
    ],
    expenseCategoryPie: [
      { categoryId: '10', categoryName: '餐饮', parentCategoryName: null, amount: '800.00', ratio: '0.6400', count: 5 },
    ],
    top10Expenses: [
      {
        id: '9', transactionNo: 'TX9', type: 1, amount: '800.00',
        categoryId: '10', categoryName: '餐饮', parentCategoryId: null, parentCategoryName: null,
        fromAccountId: '1', fromAccountName: 'A银行卡', toAccountId: null, toAccountName: null,
        channelId: '2', channelName: '微信', relatedTransactionId: null,
        occurredAt: '2026-12-01T04:00:00Z', merchant: '聚餐店', remark: '团建',
        source: 0, version: '0',
      },
    ],
  } as never)
})

describe('花销统计分区', () => {
  it('默认加载本月统计面板，展示钱包走马灯（含负余额）、趋势图、分类 TOP10 条形图与全类型饼图及高额记录', async () => {
    const router = makeRouter()
    await router.isReady()
    const wrapper = mount(SpendingStatsSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()

    expect(wrapper.text()).toContain('A银行卡')
    expect(wrapper.text()).toContain('-¥150.00')
    expect(wrapper.text()).toContain('餐饮')
    expect(wrapper.text()).toContain('消费最高 TOP10 记录')
    expect(wrapper.text()).toContain('聚餐店')
    expect(wrapper.find('canvas[aria-label="收支趋势折线图"]').exists()).toBe(true)
    expect(wrapper.find('canvas[aria-label="支出分类 TOP10 横向条形图"]').exists()).toBe(true)
    expect(wrapper.find('canvas[aria-label="支出分类全类型饼图"]').exists()).toBe(true)

    wrapper.findComponent({ name: 'CategoryTop10BarChart' }).vm.$emit('select-category', '10')
    await flushPromises()
    expect(wrapper.emitted('goDetails')?.[0]?.[0]).toMatchObject({ categoryId: '10' })
    wrapper.unmount()
  })

  it('失去记账权限后立即清空统计数据', async () => {
    const router = makeRouter()
    await router.isReady()
    const wrapper = mount(SpendingStatsSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()

    useAuth().identity = {
      user: { id: '1', username: 'Admin', displayName: '管理员' } as never,
      roleIds: [],
      permissionCodes: [],
      menus: [],
      expiresAt: '2099-01-01T00:00:00Z',
    } as never
    await flushPromises()
    expect(wrapper.text()).not.toContain('A银行卡')
    wrapper.unmount()
  })
})
