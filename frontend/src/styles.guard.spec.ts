import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { describe, it, expect } from 'vitest'

/**
 * 样式护栏：分区页面不得硬编码浅色/白色，避免深色主题下出现白块。
 * 只允许在全局 token 文件里定义颜色值。
 */
const SRC = join(process.cwd(), 'src')

function walk(dir: string, files: string[] = []): string[] {
  for (const entry of readdirSync(dir)) {
    const path = join(dir, entry)
    if (statSync(path).isDirectory()) walk(path, files)
    else if (/\.(vue|ts|css)$/.test(entry) && !entry.endsWith('.spec.ts')) files.push(path)
  }
  return files
}

const ALLOWED = [/src[\\/]styles\.css$/, /src[\\/]ui[\\/]theme\.ts$/]

describe('样式护栏', () => {
  it('页面与组件不硬编码白色或浅色底', () => {
    const offenders: string[] = []
    for (const file of walk(SRC)) {
      if (ALLOWED.some(pattern => pattern.test(file))) continue
      const source = readFileSync(file, 'utf8')
      // 允许出现在注释与浅色主题 token 之外的裸白色写法。
      const withoutComments = source.replace(/\/\*[\s\S]*?\*\//g, '').replace(/<!--[\s\S]*?-->/g, '')
      if (/#fff\b|#ffffff\b|rgba\(\s*255\s*,\s*255\s*,\s*255/i.test(withoutComments)) {
        offenders.push(file.replace(process.cwd(), ''))
      }
    }
    expect(offenders).toEqual([])
  })

  it('颜色使用统一 token 前缀', () => {
    const offenders: string[] = []
    for (const file of walk(SRC)) {
      if (ALLOWED.some(pattern => pattern.test(file))) continue
      const source = readFileSync(file, 'utf8')
      // Element Plus 内置变量与 --mc-* 之外的颜色变量视为可疑。
      const matches = source.match(/var\(--(?!mc-|el-)[a-z0-9-]+\)/gi) ?? []
      if (matches.length > 0) offenders.push(`${file.replace(process.cwd(), '')} -> ${matches[0]}`)
    }
    expect(offenders).toEqual([])
  })
})
