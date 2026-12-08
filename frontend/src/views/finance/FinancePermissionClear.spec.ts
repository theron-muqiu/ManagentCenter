import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AccountSection from './AccountSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchAccounts: vi.fn(), createAccount: vi.fn(), updateAccount: vi.fn(), createAdjustment: vi.fn(),
  fetchCategories: vi.fn(), fetchTransactions: vi.fn(), searchTransactions: vi.fn(),
  fetchTransaction: vi.fn(), createTransaction: vi.fn(), createTransfer: vi.fn(), createRefund: vi.fn(),
  updateTransaction: vi.fn(), deleteTransaction: vi.fn(), fetchBook: vi.fn(),
  fetchSummary: vi.fn(), transactionTypeLabel: {}, accountTypeLabel: {}, type: {},
}))

import { fetchAccounts } from '../../api/finance'

function identity(codes: string[]) {
  return { user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: codes, menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = identity(['menu:finance'])
  vi.mocked(fetchAccounts).mockResolvedValue([
    { id: '1', name: '现金', accountType: 0, openingBalance: '0.00', openingBalanceAt: '2024-01-01T00:00:00Z',
      currentBalance: '12.00', icon: null, color: null, sortOrder: 0, remark: null, version: '0' },
  ] as never)
})

describe('撤权后清空数据', () => {
  it('权限被收回时立即清空账户列表并提示', async () => {
    const wrapper = mount(AccountSection, { global: { plugins: [ElementPlus] } })
    await flushPromises()
    expect(wrapper.text()).toContain('现金')

    useAuth().identity = identity([])
    await flushPromises()
    expect(wrapper.text()).not.toContain('现金')
    expect(wrapper.text()).toContain('已无记账权限')
    wrapper.unmount()
  })
})
