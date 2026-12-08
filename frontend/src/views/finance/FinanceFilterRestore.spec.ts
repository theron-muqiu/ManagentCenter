import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import TransactionSection from './TransactionSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchTransactions: vi.fn(), searchTransactions: vi.fn(), fetchAccounts: vi.fn(), fetchCategories: vi.fn(),
  createTransaction: vi.fn(), createTransfer: vi.fn(), createRefund: vi.fn(), createAdjustment: vi.fn(),
  updateTransaction: vi.fn(), deleteTransaction: vi.fn(), fetchTransaction: vi.fn(), fetchBook: vi.fn(),
  fetchSummary: vi.fn(), transactionTypeLabel: {}, accountTypeLabel: {}, type: {},
}))

import { fetchAccounts, fetchCategories, fetchTransactions } from '../../api/finance'

function routerAt(query: Record<string, string>) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/finance', component: { template: '<div />' } }],
  })
  router.push({ path: '/finance', query })
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: ['menu:finance'], menus: [], expiresAt: '2099-01-01T00:00:00Z',
  } as never
  vi.mocked(fetchTransactions).mockResolvedValue({ items: [], total: 0 } as never)
  vi.mocked(fetchAccounts).mockResolvedValue([] as never)
  vi.mocked(fetchCategories).mockResolvedValue([] as never)
})

describe('筛选与分页从 URL 恢复', () => {
  it('按 URL 中的月份、类型与页码加载', async () => {
    const router = routerAt({ month: '2024-02', type: '1', page: '2' })
    await router.isReady()
    const wrapper = mount(TransactionSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const params = vi.mocked(fetchTransactions).mock.calls.at(-1)?.[0] as Record<string, unknown>
    expect(params.month).toBe('2024-02')
    expect(params.type).toBe(1)
    expect(params.page).toBe(2)
    wrapper.unmount()
  })

  it('默认月份不写入 URL，避免噪声参数', async () => {
    const router = routerAt({})
    await router.isReady()
    const wrapper = mount(TransactionSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(router.currentRoute.value.query.page).toBeUndefined()
    expect(router.currentRoute.value.query.type).toBeUndefined()
    wrapper.unmount()
  })

  it('非法月份回落到当月，不会把非法值带进请求', async () => {
    const router = routerAt({ month: '../etc', page: '9' })
    await router.isReady()
    const wrapper = mount(TransactionSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const params = vi.mocked(fetchTransactions).mock.calls.at(-1)?.[0] as Record<string, unknown>
    expect(String(params.month)).toMatch(/^\d{4}-\d{2}$/)
    expect(String(params.month)).not.toContain('..')
    expect(params.page).toBe(9)
    wrapper.unmount()
  })
})
