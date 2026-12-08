import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import BillDetailsSection from './BillDetailsSection.vue'
import { useAuth } from '../../stores/auth'

vi.mock('../../api/finance', () => ({
  fetchAccounts: vi.fn(),
  fetchChannels: vi.fn(),
  fetchCategories: vi.fn(),
  fetchTransactions: vi.fn(),
  fetchSummary: vi.fn(),
  createTransaction: vi.fn(),
  createTransfer: vi.fn(),
  updateTransaction: vi.fn(),
  deleteTransaction: vi.fn(),
  fetchRecycleBin: vi.fn(),
  restoreTransaction: vi.fn(),
  createCategory: vi.fn(),
  deleteCategory: vi.fn(),
  transactionTypeLabel: { 0: '收入', 1: '支出', 2: '转账（不计收支）', 3: '退款', 4: '余额校准' },
}))

import {
  createTransaction, fetchAccounts, fetchCategories, fetchChannels, fetchSummary, fetchTransactions,
} from '../../api/finance'

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never,
    roleIds: [],
    permissionCodes: ['menu:finance'],
    menus: [],
    expiresAt: '2099-01-01T00:00:00Z',
  } as never
  vi.mocked(fetchAccounts).mockResolvedValue([
    { id: '99', name: 'A银行卡', accountType: 1, openingBalance: '0.00', openingBalanceAt: '2000-01-01T00:00:00Z',
      currentBalance: '0.00', icon: null, color: null, sortOrder: 0, remark: null, status: 1, version: '0' },
  ] as never)
  vi.mocked(fetchChannels).mockResolvedValue([
    { id: '2', name: '支付宝', icon: null, color: null, sortOrder: 20, isSystem: true, status: 1, version: '0' },
  ] as never)
  vi.mocked(fetchCategories).mockResolvedValue([
    { id: '10', type: 1, parentId: '0', name: '餐饮', icon: null, color: null, sortOrder: 0, isSystem: 1, status: 1, version: '0', children: [] },
  ] as never)
  vi.mocked(fetchTransactions).mockResolvedValue({
    items: [
      { id: '1', transactionNo: 'TX1', type: 1, amount: '35.00', categoryId: '10', categoryName: '餐饮',
        parentCategoryId: null, parentCategoryName: null, fromAccountId: '99', fromAccountName: 'A银行卡',
        toAccountId: null, toAccountName: null, channelId: '2', channelName: '支付宝', relatedTransactionId: null,
        occurredAt: '2026-12-01T04:00:00Z', merchant: '咖啡店', remark: null, source: 0, version: '0' },
    ],
    total: 1,
  } as never)
  vi.mocked(fetchSummary).mockResolvedValue({
    month: '2026-12', income: '0.00', expense: '35.00', refund: '0.00', netExpense: '35.00',
    balance: '-35.00', savingsRate: null, transactionCount: 1,
  } as never)
  vi.mocked(createTransaction).mockResolvedValue({ id: '2' } as never)
  document.body.innerHTML = ''
})

describe('账单明细分区', () => {
  it('展示钱包与支付渠道标签及流水明细，支持新增记账弹窗', async () => {
    const wrapper = mount(BillDetailsSection, { attachTo: document.body, global: { plugins: [ElementPlus] } })
    await flushPromises()

    expect(wrapper.text()).toContain('35.00')
    expect(wrapper.text()).toContain('咖啡店')
    expect(wrapper.text()).toContain('支付宝')
    expect(wrapper.text()).toContain('A银行卡')

    const addBtn = wrapper.findAll('button').find(b => b.text().trim() === '记一笔')
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    await flushPromises()

    expect(document.body.textContent).toContain('钱包互转（不计收支）')
    wrapper.unmount()
  })
})
