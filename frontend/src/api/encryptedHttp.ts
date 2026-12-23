import axios, { type InternalAxiosRequestConfig } from 'axios'
import { cryptoMedia, openResponse, protectRequest, type Exchange } from './apiCrypto'
import type { ApiResponse } from './types'

interface Policy { response: boolean; body: unknown }
const exchanges = new WeakMap<InternalAxiosRequestConfig, { exchange: Exchange; response: boolean }>()
const terminalErrors = new Set(['400/40001', '401/40101', '403/40301', '409/40924', '413/41323', '500/50000', '503/50320', '503/50321'])
const client = axios.create({
  adapter: 'fetch', withCredentials: false, fetchOptions: { redirect: 'error' },
  validateStatus: () => true, responseType: 'text',
  transformRequest: [value => value], transformResponse: [value => value],
})

export class EncryptedTransportError extends Error {
  /** 仅携带固定提示及公共码，不传播底层配置、头、响应或凭据。 */
  constructor(readonly code = 50000, message = '加密请求未能完成，请稍后重试') { super(message) }
}

/** 验证公共包装，返回业务数据前先校验响应完整性。 */
function isEnvelope(value: unknown): value is ApiResponse<unknown> {
  return !!value && typeof value === 'object' && 'code' in value && Number.isSafeInteger(value.code)
    && 'message' in value && typeof value.message === 'string' && 'data' in value
}

client.interceptors.request.use(async config => {
  const policy = config.data as Policy
  config.data = undefined
  const { exchange, data, wrapped } = await protectRequest(config.method?.toUpperCase() ?? '', config.url ?? '', policy.body)
  config.headers.set('Accept', 'application/json')
  config.headers.set('Content-Type', cryptoMedia)
  config.headers.set('encrypt-key', wrapped)
  config.headers.set('timestamp', exchange.timestamp)
  config.headers.set('nonce', exchange.nonce)
  config.data = data
  exchanges.set(config, { exchange, response: policy.response })
  return config
})

client.interceptors.response.use(async reply => {
  const context = exchanges.get(reply.config)
  exchanges.delete(reply.config)
  if (!context || typeof reply.data !== 'string' || !Number.isInteger(reply.status) || reply.status < 200 || reply.status >= 600) {
    throw new EncryptedTransportError()
  }
  const wire: unknown = JSON.parse(reply.data)
  if (!context.response) {
    if (!isEnvelope(wire)) throw new EncryptedTransportError()
    reply.data = wire
    return reply
  }
  if (wire && typeof wire === 'object' && 'ciphertext' in wire) {
    if (Object.keys(wire).length !== 1 || typeof wire.ciphertext !== 'string' || Object.keys(reply.headers).some(name => name.toLowerCase() === 'encrypt-key')) {
      throw new EncryptedTransportError()
    }
    const envelope = await openResponse(context.exchange, reply.status, wire.ciphertext)
    if (!isEnvelope(envelope)) throw new EncryptedTransportError()
    reply.data = envelope
    return reply
  }
  // 未认证的普通错误仅用来终止请求，不进入统一会话处理。
  if (reply.status >= 400 && isEnvelope(wire) && terminalErrors.has(`${reply.status}/${wire.code}`)) {
    throw new EncryptedTransportError(wire.code)
  }
  throw new EncryptedTransportError()
}, error => {
  if (axios.isAxiosError(error) && error.config) exchanges.delete(error.config)
  throw new EncryptedTransportError()
})

/** 专用实例不允许调用者替换 adapter、地址、重定向或编码选项。 */
export async function encryptedRequest<T>(path: string, method: string, body: unknown, response: boolean, bearer?: string) {
  try {
    const reply = await client.request<ApiResponse<T>>({ url: path, method, data: { body, response } satisfies Policy,
      headers: bearer ? { Authorization: `Bearer ${bearer}` } : undefined })
    return { data: reply.data, ok: reply.status >= 200 && reply.status < 300 }
  } catch (error) {
    if (error instanceof EncryptedTransportError) throw error
    throw new EncryptedTransportError()
  }
}
