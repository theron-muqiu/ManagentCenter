import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import FinanceView from './FinanceView.vue'
import { useAuth } from '../../stores/auth'

vi.mock('./SpendingStatsSection.vue', () => ({ default: { name: 'SpendingStatsSection', template: '<div>花销统计</div>' } }))
vi.mock('./BillDetailsSection.vue', () => ({
  default: { name: 'BillDetailsSection', props: ['externalFilter', 'openRecordNonce'], template: '<div>账单明细</div>' },
}))

function routerAt(query: Record<string, string> = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/finance', component: { template: '<div />' } }],
  })
  router.push({ path: '/finance', query })
  return router
}

async function mountAt(query: Record<string, string> = {}) {
  const router = routerAt(query)
  await router.isReady()
  const wrapper = mount(FinanceView, { global: { plugins: [ElementPlus, router] } })
  await flushPromises()
  return { wrapper, router }
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: ['menu:finance'], menus: [], expiresAt: '2099-01-01T00:00:00Z',
  } as never
})

describe('记账分区白名单与按需挂载', () => {
  it('默认进入花销统计，且未激活的分区不渲染', async () => {
    const { wrapper } = await mountAt()
    expect(wrapper.findComponent({ name: 'SpendingStatsSection' }).exists()).toBe(true)
    expect(wrapper.findComponent({ name: 'BillDetailsSection' }).exists()).toBe(false)
    wrapper.unmount()
  })

  it('URL 指定合法分区时直接进入该分区', async () => {
    const { wrapper } = await mountAt({ section: 'details' })
    expect(wrapper.text()).toContain('账单明细')
    wrapper.unmount()
  })

  it('兼容旧版 section 参数并映射到对应新分区', async () => {
    const { wrapper, router } = await mountAt({ section: 'transactions' })
    expect(wrapper.findComponent({ name: 'BillDetailsSection' }).exists()).toBe(true)
    await flushPromises()
    expect(router.currentRoute.value.query.section).toBe('details')
    wrapper.unmount()
  })

  it('非法或已下线分区回落到花销统计', async () => {
    const { wrapper, router } = await mountAt({ section: '../admin' })
    expect(wrapper.findComponent({ name: 'SpendingStatsSection' }).exists()).toBe(true)
    await flushPromises()
    expect(router.currentRoute.value.query.section).toBe('stats')
    wrapper.unmount()
  })
})
