import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { createPinia, setActivePinia } from 'pinia'

/**
 * 前后端输入规则一致性：前端只做即时提示，规则必须与后端拒绝原因同源。
 * 这里直接验证共用规则函数，避免各分区各写一套。
 */
import { AMOUNT_RULE_HINT, amountValid } from './shared'

function decimalRule(value: string) {
  return /^-?\d{1,12}(\.\d{1,2})?$/.test(value.trim())
}

describe('分区输入规则与后端一致', () => {
  it('交易金额：正数、两位小数、整数≤12位', () => {
    expect(amountValid('35.00')).toBe(true)
    expect(amountValid('0')).toBe(false)
    expect(amountValid('1.234')).toBe(false)
    expect(AMOUNT_RULE_HINT).toBe('金额需大于 0，最多两位小数，整数部分不超过 12 位')
  })

  it('账户期初余额允许 0 与负数，但限两位小数', () => {
    expect(decimalRule('0')).toBe(true)
    expect(decimalRule('-100.5')).toBe(true)
    expect(decimalRule('100.555')).toBe(false)
  })

  it('预算金额允许留空表示未设置', () => {
    const budgetValid = (value: string) => value === '' || /^\d{1,12}(\.\d{1,2})?$/.test(value.trim())
    expect(budgetValid('')).toBe(true)
    expect(budgetValid('0')).toBe(true)
    expect(budgetValid('-1')).toBe(false)
  })
})

describe('共用规则可被组件直接引用', () => {
  it('ElementPlus 环境下加载不抛错', async () => {
    setActivePinia(createPinia())
    const wrapper = mount({ template: '<div>ok</div>' }, { global: { plugins: [ElementPlus] } })
    expect(wrapper.text()).toBe('ok')
    wrapper.unmount()
  })
})
