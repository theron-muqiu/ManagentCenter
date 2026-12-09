import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { ENUMS } from './enums'
import { ERROR_MESSAGES, SUCCESS_CODE } from './errors'

function catalog<T>(name: string): T {
  return JSON.parse(readFileSync(resolve(process.cwd(), '..', 'tools', 'contracts', 'catalog', name), 'utf8')) as T
}

interface EnumItem { name: string; values: { code: number; symbol: string; label: string }[] }
interface EnumDoc { domains: Record<string, EnumItem[]> }
interface ErrorItem { code: number; symbol: string; httpStatus: number; template: string }
interface ErrorDoc { errors: ErrorItem[] }

const enums = catalog<EnumDoc>('enums.json')
const errors = catalog<ErrorDoc>('errors.json')

describe('公共契约产物与清单一致', () => {
  it('每个枚举的编码唯一，且生成产物与清单编码一致', () => {
    for (const [domain, items] of Object.entries(enums.domains)) {
      for (const item of items) {
        const codes = item.values.map(value => value.code)
        expect(new Set(codes).size, `${item.name} 编码重复`).toBe(codes.length)
        expect(ENUMS[item.name]?.domain, `${item.name} 域不一致`).toBe(domain)
        expect(Object.values(ENUMS[item.name]!.values), `${item.name} 生成值不一致`).toEqual(codes)
      }
    }
  })

  it('异常码唯一，生成提示与清单模板一致', () => {
    const codes = errors.errors.map(item => item.code)
    expect(new Set(codes).size).toBe(codes.length)
    expect(Object.keys(ERROR_MESSAGES).length).toBe(errors.errors.length)
    for (const item of errors.errors) {
      expect(ERROR_MESSAGES[item.code], `错误码 ${item.code}`).toBe(item.template)
    }
    expect(SUCCESS_CODE).toBe(0)
    expect(ERROR_MESSAGES[40903]).toBe('角色已分配用户，请先解除关联')
    expect(ERROR_MESSAGES[40914]).toBe('目标账户或分类已停用')
  })
})
