import { describe, expect, it } from 'vitest'

/**
 * 隐私字段提交语义：未改动→不传（后端保留）、清空→null、改动→新值。
 * 与后端「缺省保留 / null 清除 / 新值替换，且拒绝脱敏回写」一一对应。
 */
function privateField(next: string, original: string): string | null | undefined {
  if (next === original) return undefined
  return next === '' ? null : next
}

describe('隐私字段提交语义', () => {
  it('未改动时不传字段，避免把脱敏值当原文写回', () => {
    expect(privateField('样例***', '样例***')).toBeUndefined()
    expect(Object.keys(JSON.parse(JSON.stringify({ merchant: privateField('a***', 'a***') })))).toEqual([])
  })

  it('清空传 null，表示删除该值', () => {
    expect(privateField('', '样例***')).toBeNull()
  })

  it('改动传新值', () => {
    expect(privateField('新商户', '样例***')).toBe('新商户')
  })
})
