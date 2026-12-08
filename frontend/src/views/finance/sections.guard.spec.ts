import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, it, expect } from 'vitest'

/**
 * 分区守卫检查：每个财务分区都必须有“旧响应防回盖”和“撤权清数据”。
 * 这两项缺失过一次（总览分区），用静态检查兜住，避免以后又漏。
 */
const SECTIONS = [
  'AccountSection',
  'CategorySection',
  'ChannelSection',
  'DashboardSection',
  'ReportSection',
  'RecycleBinSection',
  'TransactionSection',
]

const DIR = join(process.cwd(), 'src/views/finance')
const read = (name: string) => readFileSync(join(DIR, name + '.vue'), 'utf8')

describe('财务分区守卫', () => {
  it('每个分区都有旧响应防回盖', () => {
    const missing = SECTIONS.filter(name => {
      const source = read(name)
      return !source.includes('createLatestGuard') || !source.includes('isLatest')
    })
    expect(missing).toEqual([])
  })

  it('每个分区在权限收回后清空已加载数据', () => {
    const missing = SECTIONS.filter(name => !read(name).includes("auth.can('menu:finance')"))
    expect(missing).toEqual([])
  })

  it('带筛选的分区把筛选写回 URL', () => {
    const withUrl = ['CategorySection', 'DashboardSection', 'ReportSection',
      'RecycleBinSection', 'TransactionSection']
    const missing = withUrl.filter(name => !read(name).includes('route.query'))
    expect(missing).toEqual([])
  })
})
