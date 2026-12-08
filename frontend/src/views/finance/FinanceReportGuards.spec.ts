import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ReportSection from './ReportSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchTrend: vi.fn(), fetchCategoryStats: vi.fn(), fetchAccountAnalysis: vi.fn(), fetchYearly: vi.fn(),
  downloadMonthlySummary: vi.fn(), downloadMonthlyTrend: vi.fn(),
  fetchTransactions: vi.fn(), searchTransactions: vi.fn(), fetchAccounts: vi.fn(), fetchCategories: vi.fn(),
  createTransaction: vi.fn(), createTransfer: vi.fn(), createRefund: vi.fn(), createAdjustment: vi.fn(),
  updateTransaction: vi.fn(), deleteTransaction: vi.fn(), fetchTransaction: vi.fn(), fetchBook: vi.fn(),
  fetchSummary: vi.fn(), transactionTypeLabel: {}, accountTypeLabel: {}, type: {},
}))

import { fetchAccountAnalysis, fetchCategoryStats, fetchTrend, fetchYearly } from '../../api/finance'

function identity(codes: string[]) {
  return { user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: codes, menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = identity(['menu:finance'])
  // 用与组件模板一致的形状，避免渲染期读未定义字段产生噪音错误。
  vi.mocked(fetchTrend).mockResolvedValue({ points: [], incomeTotal: '0.00', expenseTotal: '0.00' } as never)
  vi.mocked(fetchCategoryStats).mockResolvedValue({ items: [], total: '0.00' } as never)
  vi.mocked(fetchAccountAnalysis).mockResolvedValue([] as never)
  vi.mocked(fetchYearly).mockResolvedValue({
    income: '0.00', expense: '0.00', refund: '0.00', balance: '0.00', maxExpense: null,
    maxExpenseMonth: null, months: [], categoryRanking: [],
  } as never)
})

describe('报告分区', () => {
  it('晚到的旧响应不会覆盖新结果', async () => {
    // 第一次请求故意慢，第二次快：只有第二次结果应生效。
    let resolveSlow: (value: unknown) => void = () => {}
    vi.mocked(fetchCategoryStats)
      .mockImplementationOnce(() => new Promise(resolve => { resolveSlow = resolve }) as never)
      .mockResolvedValueOnce({ items: [{ categoryId: '1', categoryName: '餐饮', amount: '20.00' }], total: '20.00' } as never)

    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ReportSection }] })
    await router.push('/')
    await router.isReady()
    const wrapper = mount(ReportSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    // 分类统计区的“查询”按钮触发第二次加载（第一次仍在等待）。
    const queryButtons = wrapper.findAll('button').filter(button => (button.text() ?? '').trim() === '查询')
    expect(queryButtons.length).toBeGreaterThan(0)
    // 逐个尝试“查询”按钮，直到分类统计真正发起第二次请求。
    for (const button of queryButtons) {
      await button.trigger('click')
      await flushPromises()
      if (vi.mocked(fetchCategoryStats).mock.calls.length > 1) break
    }
    expect(vi.mocked(fetchCategoryStats).mock.calls.length, '应发起第二次分类查询').toBeGreaterThan(1)
    await flushPromises()

    // 旧请求此时才返回，不得覆盖。
    resolveSlow({ items: [{ categoryId: '9', categoryName: '旧数据', amount: '99.00' }], total: '99.00' })
    await flushPromises()
    expect(wrapper.text()).not.toContain('旧数据')
    wrapper.unmount()
  })

  it('权限被收回后清空报告数据并提示', async () => {
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ReportSection }] })
    await router.push('/')
    await router.isReady()
    const wrapper = mount(ReportSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    useAuth().identity = identity([])
    await flushPromises()
    expect(wrapper.text()).toContain('已无记账权限')
    wrapper.unmount()
  })
})

describe('报表筛选态 URL 恢复', () => {
  it('从 URL 恢复月份与粒度，非法值退回默认', async () => {
    vi.mocked(fetchTrend).mockResolvedValue({ points: [], incomeTotal: '0.00', expenseTotal: '0.00' } as never)
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ReportSection }] })
    await router.push('/?month=2024-03&fromMonth=2024-01&toMonth=2024-03&granularity=WEEK&year=2024')
    await router.isReady()
    const wrapper = mount(ReportSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const inputs = wrapper.findAll('input')
    expect(inputs.some(input => (input.element as HTMLInputElement).value === '2024-03')).toBe(true)
    wrapper.unmount()

    const router2 = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ReportSection }] })
    await router2.push('/?month=2024-13&granularity=HACK')
    await router2.isReady()
    const wrapper2 = mount(ReportSection, { global: { plugins: [ElementPlus, router2] } })
    await flushPromises()
    // 非法月份不写入输入框（退回当前月）。
    expect(wrapper2.findAll('input').some(input => (input.element as HTMLInputElement).value === '2024-13')).toBe(false)
    wrapper2.unmount()
  })
})
