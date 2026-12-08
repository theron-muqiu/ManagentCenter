import { describe, expect, it, vi } from 'vitest'
import { AMOUNT_RULE_HINT, amountValid, createLatestGuard, createRefreshBus } from './shared'

describe('金额规则与后端保持一致', () => {
  it('接受正数且最多两位小数', () => {
    for (const value of ['1', '12.5', '12.05', '999999999999.99']) {
      expect(amountValid(value), value).toBe(true)
    }
  })

  it('拒绝零、负数、超两位小数与超长整数', () => {
    for (const value of ['0', '0.00', '-1', '1.234', '1234567890123', '', ' ', 'abc', null, undefined]) {
      expect(amountValid(value as never), String(value)).toBe(false)
    }
    expect(AMOUNT_RULE_HINT).toContain('两位小数')
  })
})

describe('刷新总线', () => {
  it('只通知订阅者一次并支持退订', () => {
    const bus = createRefreshBus()
    const listener = vi.fn()
    const off = bus.on(listener)
    bus.bump('transactions', 'accounts')
    expect(listener).toHaveBeenNthCalledWith(1, 'transactions')
    expect(listener).toHaveBeenNthCalledWith(2, 'accounts')
    off()
    bus.bump('budgets')
    expect(listener).toHaveBeenCalledTimes(2)
  })
})

describe('旧响应防回盖', () => {
  it('只有最后一次请求的结果算最新', () => {
    const guard = createLatestGuard()
    const first = guard.pick()
    const second = guard.pick()
    expect(guard.isLatest(first)).toBe(false)
    expect(guard.isLatest(second)).toBe(true)
  })
})
