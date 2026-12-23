const encoder = new TextEncoder()
const decoder = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true })
export const cryptoMedia = 'application/vnd.managementcenter.crypto-v1'

export interface Exchange {
  key: CryptoKey
  iv: Uint8Array<ArrayBuffer>
  method: string
  path: string
  timestamp: string
  nonce: string
}

let cached: { key: CryptoKey; expiresAt: number } | undefined
let pending: Promise<CryptoKey> | undefined

/** 严格使用标准 Base64 并拒绝非唯一表示。 */
function decode(text: string) {
  const bytes = Uint8Array.from(atob(text), ch => ch.charCodeAt(0))
  if (encode(bytes) !== text) throw new Error('Base64 格式不合法')
  return bytes
}

/** 分块编码，避免大报文触发函数参数数量限制。 */
function encode(bytes: Uint8Array) {
  let binary = ''
  for (let i = 0; i < bytes.length; i += 8192) binary += String.fromCharCode(...bytes.subarray(i, i + 8192))
  return btoa(binary)
}

/** 仅缓存可公开的 RSA 公钥，失败时不保留状态或发送业务请求。 */
function getPublicKey(): Promise<CryptoKey> {
  if (cached && performance.now() < cached.expiresAt) return Promise.resolve(cached.key)
  if (!pending) pending = (async () => {
    const response = await fetch('/api/public-key', { credentials: 'omit', redirect: 'error', cache: 'no-store' })
    if (!response.ok || response.headers.get('content-type')?.split(';', 1)[0] !== 'application/x-pem-file') throw new Error('公钥不可用')
    const match = /^-----BEGIN PUBLIC KEY-----\r?\n([A-Za-z0-9+/=\r\n]+)\r?\n-----END PUBLIC KEY-----\r?\n?$/.exec(await response.text())
    if (!match) throw new Error('公钥格式不合法')
    const key = await crypto.subtle.importKey('spki', decode(match[1].replace(/[\r\n]/g, '')), { name: 'RSA-OAEP', hash: 'SHA-256' }, false, ['encrypt'])
    if ((key.algorithm as RsaHashedKeyAlgorithm).modulusLength !== 2048) throw new Error('公钥长度不合法')
    cached = { key, expiresAt: performance.now() + 60_000 }
    return key
  })().finally(() => { pending = undefined })
  return pending
}

/** 绑定方向、路由与请求元数据；响应另外绑定 HTTP 状态。 */
function aad(exchange: Exchange, status?: number) {
  const fields = ['MC-API-CRYPTO-V1', status === undefined ? 'REQ' : 'RES', exchange.method, exchange.path, exchange.timestamp, exchange.nonce]
  if (status !== undefined) fields.push(String(status))
  return encoder.encode(fields.join('\n'))
}

/** 为单个请求生成 AES 与 IV；密钥原始字节不进入 axios 配置或 Web Storage。 */
export async function protectRequest(method: string, path: string, body: unknown) {
  if (!globalThis.crypto?.subtle || !['POST', 'PUT'].includes(method) || !/^\/api(?:\/[A-Za-z0-9._~-]+)+$/.test(path)
      || path.split('/').some(segment => segment === '.' || segment === '..') || !body || typeof body !== 'object' || Array.isArray(body)) {
    throw new Error('加密请求不合法')
  }
  const publicKey = await getPublicKey()
  const plaintext = encoder.encode(JSON.stringify(body))
  let raw: Uint8Array<ArrayBuffer> | undefined
  try {
    // 16,384 个 Base64 字符对应最多 12,288 字节，需留出 IV 和标签。
    if (plaintext.length > 12_288 - 28 || plaintext[0] !== 0x7b) throw new Error('加密请求体不合法')
    raw = crypto.getRandomValues(new Uint8Array(32))
    const wrapped = await crypto.subtle.encrypt({ name: 'RSA-OAEP' }, publicKey, raw)
    const key = await crypto.subtle.importKey('raw', raw, 'AES-GCM', false, ['encrypt', 'decrypt'])
    const exchange: Exchange = { key, iv: crypto.getRandomValues(new Uint8Array(12)), method, path,
      timestamp: String(Date.now()), nonce: crypto.randomUUID() }
    const ciphertext = await crypto.subtle.encrypt({ name: 'AES-GCM', iv: exchange.iv, additionalData: aad(exchange), tagLength: 128 }, key, plaintext)
    const packet = new Uint8Array(12 + ciphertext.byteLength)
    packet.set(exchange.iv)
    packet.set(new Uint8Array(ciphertext), 12)
    const data = encode(packet)
    if (data.length > 16_384) throw new Error('加密请求体超过限制')
    return { exchange, data, wrapped: encode(new Uint8Array(wrapped)) }
  } finally {
    raw?.fill(0)
    plaintext.fill(0)
  }
}

/** 使用本次请求 AES 校验并开启响应，不接受方向位错误或篡改后的状态。 */
export async function openResponse(exchange: Exchange, status: number, ciphertext: string): Promise<unknown> {
  const packet = decode(ciphertext)
  if (packet.length <= 28 || ((packet[0] ^ exchange.iv[0]) & 0x80) !== 0x80) throw new Error('响应 IV 不合法')
  const plain = new Uint8Array(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: packet.slice(0, 12),
    additionalData: aad(exchange, status), tagLength: 128 }, exchange.key, packet.subarray(12)))
  try { return JSON.parse(decoder.decode(plain)) } finally { plain.fill(0) }
}
