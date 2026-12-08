import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import RecycleBinSection from './RecycleBinSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchRecycleBin: vi.fn(), restoreTransaction: vi.fn(), purgeTransaction: vi.fn(),
  fetchTransactions: vi.fn(), searchTransactions: vi.fn(), fetchAccounts: vi.fn(), fetchCategories: vi.fn(),
  createTransaction: vi.fn(), createTransfer: vi.fn(), createRefund: vi.fn(), createAdjustment: vi.fn(),
  updateTransaction: vi.fn(), deleteTransaction: vi.fn(), fetchTransaction: vi.fn(), fetchBook: vi.fn(),
  fetchSummary: vi.fn(), transactionTypeLabel: {}, accountTypeLabel: {}, type: {},
}))

import { fetchRecycleBin } from '../../api/finance'

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: ['menu:finance'], menus: [], expiresAt: '2099-01-01T00:00:00Z',
  } as never
  vi.mocked(fetchRecycleBin).mockResolvedValue({ items: [], total: 3 } as never)
})

describe('回收站撤权', () => {
  it('权限被收回后清空列表并提示', async () => {
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: RecycleBinSection }] })
    await router.push('/')
    await router.isReady()
    const wrapper = mount(RecycleBinSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()

    useAuth().identity = {
      user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
      permissionCodes: [], menus: [], expiresAt: '2099-01-01T00:00:00Z',
    } as never
    await flushPromises()
    expect(wrapper.text()).toContain('已无记账权限')
    wrapper.unmount()
  })
})
