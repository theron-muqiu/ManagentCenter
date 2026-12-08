import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { ApiError, getToken, request, setBlocked, setToken } from './http'

beforeEach(() => { setToken(null); setBlocked(false) })
afterEach(() => { vi.unstubAllGlobals(); setToken(null); setBlocked(false) })

it('统一响应结构：成功返回 data，业务失败抛出数字码且不泄漏服务端原文', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(new Response(
    JSON.stringify({ code: 0, message: 'success', data: { total: 1 } }), { status: 200 })))
  await expect(request<{ total: number }>('/probe')).resolves.toEqual({ total: 1 })

  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(new Response(
    JSON.stringify({ code: 40023, message: '枚举编码或类型不合法', data: { traceId: 't-1', issues: [] } }), { status: 400 })))
  const failure = await request('/probe').catch(error => error)
  expect(failure).toBeInstanceOf(ApiError)
  expect((failure as ApiError).code).toBe(40023)
  expect((failure as ApiError).message).toBe('枚举编码或类型不合法')
})

it('认证失效与依赖不可用按公共码处理，错误响应不被当成成功数据', async () => {
  setToken('credential')
  const expired = vi.fn()
  window.addEventListener('auth-expired', expired)
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(new Response(
    JSON.stringify({ code: 40101, message: '登录凭证无效或已失效', data: null }), { status: 401 })))
  await expect(request('/probe')).rejects.toBeInstanceOf(ApiError)
  expect(getToken()).toBeNull()
  expect(expired).toHaveBeenCalled()
  window.removeEventListener('auth-expired', expired)

  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(new Response(
    JSON.stringify({ code: 50301, message: '认证服务暂时不可用', data: null }), { status: 503 })))
  await expect(request('/probe')).rejects.toMatchObject({ code: 50301 })
})
