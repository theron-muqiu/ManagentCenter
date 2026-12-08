import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, it, expect, vi } from 'vitest'
import RecycleBinSection from './RecycleBinSection.vue'
import { useAuth } from '../../stores/auth'

const fetchRecycleBin = vi.fn()
vi.mock('../../api/finance', async () => {
  const actual = await vi.importActual<typeof import('../../api/finance')>('../../api/finance')
  return {
    ...actual,
    fetchRecycleBin: (...args: unknown[]) => fetchRecycleBin(...args),
    restoreTransaction: vi.fn(),
  }
})

describe('回收站分区', () => {
  beforeEach(() => { setActivePinia(createPinia()); fetchRecycleBin.mockReset() })

  it('从 URL 恢复页码，非法值退回第一页', async () => {
    fetchRecycleBin.mockResolvedValue({ items: [], total: 0 })
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: RecycleBinSection }] })
    await router.push('/?page=3')
    await router.isReady()
    const wrapper = mount(RecycleBinSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(fetchRecycleBin).toHaveBeenCalledWith(3, 20)
    wrapper.unmount()

    fetchRecycleBin.mockClear()
    await router.push('/?page=abc')
    const wrapper2 = mount(RecycleBinSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(fetchRecycleBin).toHaveBeenCalledWith(1, 20)
    wrapper2.unmount()
  })

  it('撤权后立即清空已加载的回收站数据', async () => {
    fetchRecycleBin.mockResolvedValue({ items: [{ id: '1', transactionNo: 'T-1', amount: '9.00', deletedAt: '2024-01-01T00:00:00Z' }], total: 1 })
    const auth = useAuth()
    auth.identity = { user: { id: '1', username: 'Admin', displayName: '管理员' }, roleIds: [], permissionCodes: ['menu:finance'], menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: RecycleBinSection }] })
    await router.push('/')
    await router.isReady()
    const wrapper = mount(RecycleBinSection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(wrapper.text()).toContain('T-1')

    auth.identity = {
      user: { id: '1', username: 'Admin', displayName: '管理员' }, roleIds: [], permissionCodes: [],
      menus: [], expiresAt: '2099-01-01T00:00:00Z',
    } as never
    await flushPromises()
    expect(wrapper.text()).not.toContain('T-1')
    expect(wrapper.text()).toContain('无记账权限')
    wrapper.unmount()
  })
})
