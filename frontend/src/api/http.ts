import type { ApiResponse, Identity } from './types'
import { encryptedRequest, EncryptedTransportError } from './encryptedHttp'

const tokenKey = 'rbac.accessToken'
let token = sessionStorage.getItem(tokenKey)
let refresh: (() => Promise<Identity | null>) | undefined
let blocked = false
export class ApiError extends Error {
  constructor(public code: number, message: string) { super(message) }
}
export function setToken(value: string | null) {
  token = value
  if (value) sessionStorage.setItem(tokenKey, value)
  else sessionStorage.removeItem(tokenKey)
}
export function getToken() { return token }
export function setBlocked(value: boolean) { blocked = value }
export function registerRefresh(handler: () => Promise<Identity | null>) { refresh = handler }
/** 标记的请求经专用加密传输；只有已验证的结果进入原有会话处理。 */
export async function request<T>(path: string, method = 'GET', body?: unknown, syncIdentity = true,
  encryption?: { response: boolean }): Promise<T> {
  if (blocked && path !== '/auth/me' && path !== '/auth/login') throw new ApiError(50301, '暂时无法确认登录状态，请先重新检查')
  let data: ApiResponse<T>
  let ok: boolean
  if (encryption || path === '/auth/login') {
    try {
      ({ data, ok } = await encryptedRequest<T>('/api' + path, method, body,
        path === '/auth/login' || !!encryption?.response, path !== '/auth/login' ? token ?? undefined : undefined))
    } catch (error) {
      if (error instanceof EncryptedTransportError) throw new ApiError(error.code, error.message)
      throw new ApiError(50000, '加密请求未能完成，请稍后重试')
    }
  } else {
    let response: Response
    try {
      response = await fetch('/api' + path, { method, credentials: 'omit', headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      }, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
    } catch { throw new ApiError(50000, '连接失败，请稍后再试') }
    ok = response.ok
    data = await response.json().catch(() => ({ code: 50000, message: '服务暂时不可用', data: null as T }))
  }
  if (data.code === 40101) { setToken(null); window.dispatchEvent(new Event('auth-expired')) }
  if (data.code === 50301) { blocked = true; window.dispatchEvent(new Event('auth-unavailable')) }
  if (syncIdentity && token && (data.code === 0 || data.code === 40301)) await refresh?.()
  if (!ok || data.code !== 0) throw new ApiError(data.code, data.message)
  return data.data as T
}
