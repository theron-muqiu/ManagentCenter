import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CategorySection from './CategorySection.vue'
import { useAuth } from '../../stores/auth'

const fetchCategories = vi.fn()

vi.mock('../../api/finance', async () => {
  const actual = await vi.importActual<typeof import('../../api/finance')>('../../api/finance')
  return {
    ...actual,
    fetchCategories: (...args: unknown[]) => fetchCategories(...args),
    createCategory: vi.fn(), updateCategory: vi.fn(), deleteCategory: vi.fn(), sortCategories: vi.fn(),
  }
})

const identity = { user: { id: '1', username: 'Admin', displayName: '管理员' }, roleIds: [],
  permissionCodes: ['menu:finance'], menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never

function routerAt(query: Record<string, string> = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: { template: '<div />' } }],
  })
  void router.push({ path: '/', query })
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = identity
  fetchCategories.mockReset().mockResolvedValue([])
})

describe('分类分区的 URL 恢复', () => {
  it('分类类型只接受 0/1，其他值退回支出', async () => {
    const router = routerAt({ type: '0' })
    await router.isReady()
    const wrapper = mount(CategorySection, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(fetchCategories).toHaveBeenCalledWith(0)
    wrapper.unmount()

    fetchCategories.mockClear()
    const router2 = routerAt({ type: '9' })
    await router2.isReady()
    const wrapper2 = mount(CategorySection, { global: { plugins: [ElementPlus, router2] } })
    await flushPromises()
    expect(fetchCategories).toHaveBeenCalledWith(1)
    wrapper2.unmount()
  })
})
