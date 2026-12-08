import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it } from 'vitest'
import { createRouter, createWebHistory } from 'vue-router'
import SystemNavigation from './SystemNavigation.vue'
import { useAuth } from '../stores/auth'

/** 两级分组 + 深层叶节点：验证递归高亮与可访问性属性。 */
const menus = [
  {
    code: 'system', name: '系统管理', routePath: null,
    children: [
      {
        code: 'access', name: '权限中心', routePath: null,
        children: [
          { code: 'users', name: '用户管理', routePath: '/users', children: [] },
          { code: 'roles', name: '角色管理', routePath: '/roles', children: [] },
        ],
      },
    ],
  },
]

function routerAt(path: string) {
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/users', component: { template: '<div />' } },
      { path: '/roles', component: { template: '<div />' } },
    ],
  })
  router.push(path)
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuth().identity = {
    user: { id: '1', username: 'Admin', displayName: '管理员' } as never,
    roleIds: [], permissionCodes: ['system:user:query'], expiresAt: '2099-01-01T00:00:00Z',
    menus: menus as never,
  } as never
})

describe('主导航', () => {
  it('深层叶节点也能高亮当前路由', async () => {
    const router = routerAt('/users')
    await router.isReady()
    const wrapper = mount(SystemNavigation, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const current = wrapper.find('.is-current .navigation-node')
    expect(current.exists(), '应有当前节点高亮').toBe(true)
    expect(current.text()).toBe('用户管理')
    wrapper.unmount()
  })

  it('工作台路由高亮 home，并提供可访问名称', async () => {
    const router = routerAt('/')
    await router.isReady()
    const wrapper = mount(SystemNavigation, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    expect(wrapper.find('.navigation-tree').attributes('aria-label')).toBe('管理导航')
    expect(wrapper.findAll('.navigation-node').some(node => node.text() === '工作台')).toBe(true)
    wrapper.unmount()
  })

  it('账单管理菜单展开为花销统计、账单明细两个独立子菜单', async () => {
    useAuth().identity!.menus = [{ code: 'menu:finance', name: '记账管理', routePath: '/finance', children: [] }] as never
    const router = createRouter({
      history: createWebHistory(),
      routes: [
        { path: '/', component: { template: '<div />' } },
        { path: '/finance/stats', component: { template: '<div />' } },
        { path: '/finance/details', component: { template: '<div />' } },
      ],
    })
    router.push('/finance/details')
    await router.isReady()
    const wrapper = mount(SystemNavigation, { global: { plugins: [ElementPlus, router] } })
    await flushPromises()
    const names = wrapper.findAll('.navigation-node').map(node => node.text())
    expect(names).toEqual(expect.arrayContaining(['账单管理', '花销统计', '账单明细']))
    expect(names).not.toContain('账单导入')
    expect(wrapper.find('.is-current .navigation-node').text()).toBe('账单明细')
    wrapper.unmount()
  })
})
