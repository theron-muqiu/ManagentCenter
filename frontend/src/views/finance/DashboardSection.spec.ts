import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import DashboardSection from './DashboardSection.vue'
import { useAuth } from '../../stores/auth'

const fetchDashboard = vi.fn()

vi.mock('../../api/finance', async () => {
  const actual = await vi.importActual<typeof import('../../api/finance')>('../../api/finance')
  return {
    ...actual,
    fetchDashboard: (...args: unknown[]) => fetchDashboard(...args),
    downloadMonthlySummary: vi.fn(),
  }
})

const identity = (codes: string[]) => ({ user: { id: '1', username: 'Admin', displayName: '管理员' },
  roleIds: [], permissionCodes: codes, menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never)

// 形状必须与组件模板读取的字段一致：accounts / categoryRanking / budget.configured 等。
const dashboard = {
  month: '2024-05',
  summary: { month: '2024-05', income: '1000.00', expense: '300.00', refund: '0.00',
    netExpense: '300.00', balance: '700.00', savingsRate: '70', transactionCount: 3 },
  accounts: [], categoryRanking: [],
  budget: { configured: false, categories: [], total: null },
} as never

function routerAt(query: Record<string, string> = {}) {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { template: '<div />' } }] })
  void router.push({ path: '/', query })
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = identity(['menu:finance'])
  fetchDashboard.mockReset().mockResolvedValue(dashboard)
})

describe('总览分区', () => {
  it('金额与计数全部来自接口，不显示伪造指标', async () => {
    const router = routerAt({ month: '2024-05' })
    await router.isReady()
    const wrapper = mount(DashboardSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(fetchDashboard).toHaveBeenCalledWith('2024-05')
    const text = wrapper.text()
    // 接口给出的值必须出现在页面上（格式化后）。
    expect(text).toContain('1000.00')
    expect(text).toContain('300.00')
    // 常见的伪造指标不应出现。
    for (const fake of ['健康分', '预测', '预计下月', '评分']) expect(text).not.toContain(fake)
    wrapper.unmount()
  })

  it('非法月份退回当前月，不把非法值传给接口', async () => {
    const router = routerAt({ month: '2024-13' })
    await router.isReady()
    const wrapper = mount(DashboardSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const called = fetchDashboard.mock.calls[0]?.[0] as string
    expect(called).not.toBe('2024-13')
    expect(/^\d{4}-(0[1-9]|1[0-2])$/.test(called)).toBe(true)
    wrapper.unmount()
  })

  it('晚到的旧响应不会覆盖新结果', async () => {
    let resolveFirst: (value: unknown) => void = () => {}
    fetchDashboard.mockImplementationOnce(() => new Promise(resolve => { resolveFirst = resolve }))
    fetchDashboard.mockResolvedValueOnce({ ...(dashboard as object), summary: {
      ...(dashboard as { summary: object }).summary, income: '2222.00' } } as never)

    const router = routerAt({ month: '2024-05' })
    await router.isReady()
    const wrapper = mount(DashboardSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    // 第二次加载先完成。
    const vm = wrapper.vm as unknown as { $: { setupState: { load: () => Promise<void> } } }
    await vm.$.setupState.load()
    await flushPromises()
    resolveFirst(dashboard)
    await flushPromises()
    expect(wrapper.text()).toContain('2222.00')
    wrapper.unmount()
  })

  it('撤权后清空总览并提示', async () => {
    const router = routerAt()
    await router.isReady()
    const wrapper = mount(DashboardSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(wrapper.text()).toContain('1000.00')

    useAuth().identity = identity([])
    await flushPromises()
    expect(wrapper.text()).not.toContain('1000.00')
    expect(wrapper.text()).toContain('无记账权限')
    wrapper.unmount()
  })
})
