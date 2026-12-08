import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { expect, it, vi } from 'vitest'
import ElementPlus from 'element-plus'
import AdminLayout from './AdminLayout.vue'
import { useAuth } from '../stores/auth'

it('移动导航使用组件抽屉，切换页面后关闭并聚焦内容', async () => {
  vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
  setActivePinia(createPinia())
  useAuth().identity = { user: { username: 'Reader', displayName: '查看者' } as never, roleIds: [], permissionCodes: [], menus: [{ code: 'system', name: '系统管理', routePath: null, children: [{ code: 'users', name: '用户管理', routePath: '/system/users', children: [] }] }], expiresAt: '2099-01-01T00:00:00Z' }
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { template: '<p>工作台</p>' } }, { path: '/system/users', component: { template: '<p>用户管理</p>' } }] })
  await router.push('/')
  const wrapper = mount(AdminLayout, { attachTo: document.body, global: { plugins: [router, ElementPlus], stubs: { ChangePasswordDialog: true } } })
  await wrapper.get('.mobile-toggle').trigger('click')
  await flushPromises()
  const drawer = wrapper.findComponent({ name: 'ElDrawer' })
  expect(drawer.props('modelValue')).toBe(true)
  expect(drawer.props('closeOnPressEscape')).toBe(true)
  expect(drawer.props('lockScroll')).toBe(true)
  const tree = wrapper.findComponent({ name: 'ElTree' })
  const group = tree.findAll('[role=treeitem]')[1]!
  expect(group.attributes('aria-expanded')).toBe('true')
  await group.find('.el-tree-node__expand-icon').trigger('click')
  expect(group.attributes('aria-expanded')).toBe('false')
  await group.find('.el-tree-node__expand-icon').trigger('click')
  expect(group.attributes('aria-expanded')).toBe('true')
  await tree.findAll('.el-tree-node__content')[2]!.trigger('click')
  await flushPromises()
  expect(drawer.props('modelValue')).toBe(false)
  expect(document.activeElement).toBe(wrapper.get('main').element)
  drawer.vm.$emit('closed')
  await flushPromises()
  expect(document.activeElement).toBe(wrapper.get('main').element)
  wrapper.unmount()
  vi.unstubAllGlobals()
})

it('移动导航的 aria-controls 指向真实存在的元素，关闭后焦点回到入口', async () => {
  // 视口判定走 window.matchMedia，这里模拟移动端。
  vi.stubGlobal('matchMedia', ((query: string) => ({
    matches: query.includes('max-width: 900px'), media: query, onchange: null,
    addListener: () => {}, removeListener: () => {}, addEventListener: () => {}, removeEventListener: () => {},
    dispatchEvent: () => false,
  })))
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: { template: '<div />' } }, { path: '/users', component: { template: '<div />' } }],
  })
  router.push('/')
  await router.isReady()
  setActivePinia(createPinia())
  useAuth().identity = { user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: [], menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
  const wrapper = mount(AdminLayout, { global: { plugins: [ElementPlus, router] }, attachTo: document.body })
  await flushPromises()
  const toggle = wrapper.findAll('button').find(button => (button.text() ?? '').trim() === ''
    && button.attributes('aria-controls') === 'primary-navigation')
  expect(toggle, '移动端应出现导航入口').toBeTruthy()
  await toggle!.trigger('click')
  await flushPromises()
  expect(document.getElementById('primary-navigation'), 'aria-controls 目标必须存在').not.toBeNull()
  wrapper.unmount()
})

it('Esc 关闭移动抽屉并把焦点还给导航入口', async () => {
  vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
  setActivePinia(createPinia())
  useAuth().identity = { user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: [], menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: { template: '<p>工作台</p>' } }],
  })
  await router.push('/')
  await router.isReady()
  const wrapper = mount(AdminLayout, { global: { plugins: [ElementPlus, router] }, attachTo: document.body })
  await flushPromises()
  const toggle = wrapper.findAll('button').find(button => button.attributes('aria-controls') === 'primary-navigation')
  await toggle!.trigger('click')
  await flushPromises()
  expect(toggle!.attributes('aria-expanded')).toBe('true')

  document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
  await flushPromises()
  expect(toggle!.attributes('aria-expanded')).toBe('false')
  expect(document.activeElement).toBe(toggle!.element)
  wrapper.unmount()
})

it('跳过链接指向存在的主内容区域', async () => {
  vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
  setActivePinia(createPinia())
  useAuth().identity = { user: { id: '1', username: 'Admin', displayName: '管理员' } as never, roleIds: [],
    permissionCodes: [], menus: [], expiresAt: '2099-01-01T00:00:00Z' } as never
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { template: '<p>工作台</p>' } }] })
  await router.push('/')
  await router.isReady()
  const wrapper = mount(AdminLayout, { global: { plugins: [ElementPlus, router] }, attachTo: document.body })
  await flushPromises()
  const skip = wrapper.find('.skip-link')
  expect(skip.attributes('href')).toBe('#main-content')
  expect(wrapper.find('#main-content').attributes('tabindex')).toBe('-1')
  wrapper.unmount()
})
