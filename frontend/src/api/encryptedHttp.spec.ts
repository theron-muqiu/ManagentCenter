import { webcrypto } from 'node:crypto'
import { afterEach, expect, it, vi } from 'vitest'

const encoder = new TextEncoder()
const decoder = new TextDecoder()

/** 在测试对端按线协议解封、解密和写回；不使用客户端实现的内部 helper。 */
it('实际 axios Fetch 传输合并公钥读取、逐请求生成 AES、验证响应并维持登录会话', async () => {
  vi.stubGlobal('crypto', webcrypto)
  const pair = await webcrypto.subtle.generateKey({ name: 'RSA-OAEP', modulusLength: 2048,
    publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['encrypt', 'decrypt'])
  const spki = Buffer.from(await webcrypto.subtle.exportKey('spki', pair.publicKey)).toString('base64')
  let invalidPem = true
  let publicCalls = 0
  const seen = new Set<string>()
  let mode: 'ok' | 'tamper' | 'plainError' | 'status' | 'swap' | 'reflect' | 'network' = 'ok'
  let earlierResponse: string | undefined
  const adapter = vi.fn(async (input: RequestInfo | URL) => {
    if (typeof input === 'string' && input === '/api/public-key') {
      publicCalls++
      return new Response(invalidPem ? 'not a PEM' : `-----BEGIN PUBLIC KEY-----\n${spki}\n-----END PUBLIC KEY-----\n`,
        { headers: { 'Content-Type': 'application/x-pem-file' } })
    }
    if (typeof input === 'string' && input === '/api/auth/me') {
      return Response.json({ code: 0, message: 'success', data: { user: { id: '1' }, permissionCodes: ['user:query'] } })
    }
    if (!(input instanceof Request)) throw new Error('测试预期 Fetch adapter 构造原生 Request')
    expect(input.method).toBe('POST')
    expect(input.credentials).toBe('omit')
    expect(input.redirect).toBe('error')
    expect(input.headers.has('Authorization')).toBe(false)
    expect(input.headers.get('Content-Type')).toBe('application/vnd.managementcenter.crypto-v1')
    const encoded = await input.text()
    expect(encoded).toMatch(/^[A-Za-z0-9+/]+={0,2}$/)
    expect(encoded).not.toContain('example-password')
    const encryptedKey = Uint8Array.from(Buffer.from(input.headers.get('encrypt-key')!, 'base64'))
    const raw = await webcrypto.subtle.decrypt('RSA-OAEP', pair.privateKey, encryptedKey)
    const identity = Buffer.from(raw).toString('hex')
    expect(seen.has(identity)).toBe(false)
    seen.add(identity)
    const key = await webcrypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt'])
    const bytes = Uint8Array.from(Buffer.from(encoded, 'base64'))
    const reqIv = bytes.slice(0, 12)
    const metadata = [input.method, new URL(input.url).pathname, input.headers.get('timestamp'), input.headers.get('nonce')]
    const plaintext = await webcrypto.subtle.decrypt({ name: 'AES-GCM', iv: reqIv,
      additionalData: encoder.encode(['MC-API-CRYPTO-V1', 'REQ', ...metadata].join('\n')) }, key, bytes.slice(12))
    expect(JSON.parse(decoder.decode(plaintext))).toEqual({ username: 'demo', password: 'example-password' })
    if (mode === 'swap') {
      expect(earlierResponse).toBeDefined()
      return Response.json({ ciphertext: earlierResponse })
    }
    if (mode === 'reflect') return Response.json({ ciphertext: encoded })
    if (mode === 'network') throw new Error('fixture network failure')
    if (mode === 'plainError') return Response.json({ code: 40101, message: 'untrusted', data: null }, { status: 401 })
    const iv = webcrypto.getRandomValues(new Uint8Array(12))
    iv[0] = (iv[0] & 127) | ((reqIv[0] ^ 128) & 128)
    const payload = encoder.encode(JSON.stringify({ code: 0, message: 'success', data: { token: 'new-fixture-token' } }))
    const sealed = new Uint8Array(await webcrypto.subtle.encrypt({ name: 'AES-GCM', iv,
      additionalData: encoder.encode(['MC-API-CRYPTO-V1', 'RES', ...metadata, 200].join('\n')) }, key, payload))
    if (mode === 'tamper') sealed[0] ^= 1
    const ciphertext = Buffer.concat([iv, sealed]).toString('base64')
    if (mode === 'ok') earlierResponse = ciphertext
    return Response.json({ ciphertext }, { status: mode === 'status' ? 201 : 200 })
  })
  const NativeRequest = Request
  vi.stubGlobal('Request', class extends NativeRequest {
    constructor(input: RequestInfo | URL, init?: RequestInit) {
      super(typeof input === 'string' ? new URL(input, window.location.origin) : input, init)
    }
  })
  vi.stubGlobal('fetch', adapter)
  const { request, getToken, setToken } = await import('./http')
  const credentials = { username: 'demo', password: 'example-password' }
  const login = () => request('/auth/login', 'POST', credentials, false, { response: true })
  setToken('old-fixture-token')
  await expect(login()).rejects.toMatchObject({ code: 50000 })
  expect(adapter).toHaveBeenCalledTimes(1)
  invalidPem = false
  await expect(Promise.all([login(), login()])).resolves.toEqual([{ token: 'new-fixture-token' }, { token: 'new-fixture-token' }])
  expect(publicCalls).toBe(2)
  for (const failure of ['tamper', 'status', 'plainError', 'swap', 'reflect', 'network'] as const) {
    mode = failure as typeof mode
    await expect(login()).rejects.toMatchObject({ code: failure === 'plainError' ? 40101 : 50000 })
    expect(getToken()).toBe('old-fixture-token')
  }
  mode = 'ok'
  const { createPinia, setActivePinia } = await import('pinia')
  const { useAuth } = await import('../stores/auth')
  setActivePinia(createPinia())
  const auth = useAuth()
  await auth.login(credentials.username, credentials.password)
  expect(getToken()).toBe('new-fixture-token')
  expect(auth.can('user:query')).toBe(true)
  expect(publicCalls).toBe(2)
  expect(sessionStorage.length).toBe(1)
  expect(sessionStorage.getItem('rbac.accessToken')).toBe('new-fixture-token')
  expect(localStorage.length).toBe(0)
})

it('浏览器可开启 Java 生成的相同固定响应向量', async () => {
  vi.stubGlobal('crypto', webcrypto)
  const { openResponse } = await import('./apiCrypto')
  const key = await crypto.subtle.importKey('raw', Uint8Array.from({ length: 32 }, (_, i) => i), 'AES-GCM', false, ['decrypt'])
  const exchange = { key, iv: new Uint8Array(12), method: 'POST', path: '/api/auth/login',
    timestamp: '1730000000000', nonce: 'd8ae1c70-d751-4925-b526-f1f5c9d5875c' }
  const vector = 'gAECAwQFBgcICQoLUqie96OXb+bqP8Xa6OKb0tBl5dy7maSIxABrGo8U87jHTbN69by+rBF6b/luaOq1LWMhOfgipDFweQ=='
  await expect(openResponse(exchange, 200, vector)).resolves.toEqual({ code: 0, message: 'success', data: null })
  await expect(openResponse(exchange, 201, vector)).rejects.toThrow()
})

afterEach(() => { vi.unstubAllGlobals(); sessionStorage.clear(); localStorage.clear() })
