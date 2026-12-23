import { House, User, Key, Document, Unlock, Money, DataAnalysis, List } from '@element-plus/icons-vue'
import type { Menu } from '../api/types'

/** 页面说明与图标；实际导航入口仍以服务端授权菜单为准。 */
export const pageInfo = {
  '/': { name: '工作台', section: '概览', icon: House, description: '你的管理工作，从这里开始。' },
  '/system/users': { name: '用户管理', section: '系统管理', icon: User, description: '管理账号资料、登录状态与角色分配。' },
  '/system/roles': { name: '角色管理', section: '系统管理', icon: Key, description: '按职责组织权限，让每位成员各司其职。' },
  '/audit/operations': { name: '操作记录', section: '日志管理', icon: Document, description: '追溯关键变更，查看每次操作的处理结果。' },
  '/audit/logins': { name: '登录日志', section: '日志管理', icon: Unlock, description: '查看登录活动，及时了解账号访问情况。' },
  '/finance': { name: '账单管理', section: '账单管理', icon: Money, description: '人工记账、多钱包与支付渠道统计中心。' },
  '/finance/stats': { name: '花销统计', section: '账单管理', icon: DataAnalysis, description: '多钱包走马灯、收支趋势折线图与支出分类分布。' },
  '/finance/details': { name: '账单明细', section: '账单管理', icon: List, description: '记一笔、钱包互转、流水筛选与钱包渠道配置。' },
  '/poe2/tablets': { name: '石板市集', section: '市集看板', icon: DataAnalysis, description: '石板词缀档位价格看板、加载状态与通货汇率换算。' },
  '/forbidden': { name: '访问受限', section: '工作台', icon: House, description: '' },
  '/unavailable': { name: '服务暂不可用', section: '工作台', icon: House, description: '' },
}

const FINANCE_CHILDREN: Menu[] = [
  { code: 'finance:stats', name: '花销统计', routePath: '/finance/stats', children: [] },
  { code: 'finance:details', name: '账单明细', routePath: '/finance/details', children: [] },
]

/** 将服务端下发的 menu:finance 节点展开为账单管理下的三个独立子菜单。 */
export function expandFinanceMenus(menus: Menu[]): Menu[] {
  return menus.map(item => {
    if (item.code === 'menu:finance' && (!item.children || item.children.length === 0)) {
      return {
        code: item.code,
        name: '账单管理',
        routePath: null,
        children: FINANCE_CHILDREN,
      }
    }
    return item
  })
}
