import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { handover, recoveryState } from './handover'

const userId = 'staff-1'
const recordId = '93000000-0000-4000-8000-000000000004'
const first = { verificationMethod: '校园卡+特征核对' }
const result = {
  custodyRecordId: recordId, status: 'CLAIMED', handoverId: 'handover-1',
  handedOverAt: '2026-12-01T10:00:00Z', handedOverBy: userId,
}
const storage = new Map<string, string>()
const post = vi.fn<typeof fetch>()
let currentUser = userId

beforeEach(() => {
  storage.clear()
  post.mockReset()
  currentUser = userId
  vi.stubGlobal('sessionStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
    removeItem: (key: string) => storage.delete(key),
  })
  vi.stubGlobal('fetch', (url: string, init: RequestInit) => {
    if (url === '/api/v1/auth/me') {
      return Response.json({ data: { userId: currentUser, roles: ['R3'] } }, {
        headers: { 'X-CSRF-TOKEN': 'session-secret' },
      })
    }
    return post(url, init)
  })
})

afterEach(() => vi.unstubAllGlobals())

it('keeps only the original key and method after response loss; verifies explicitly after reload', async () => {
  post.mockRejectedValueOnce(new TypeError('connection lost'))
    .mockResolvedValueOnce(Response.json({ data: result }, { status: 201 }))
  const summary = { ...first, note: 'private', evidence: 'private', itemName: '黑色雨伞' }
  await expect(handover(userId, recordId, summary)).rejects.toThrow()
  expect(post).toHaveBeenCalledOnce()
  const [url, init] = post.mock.calls[0]
  expect(url).toBe(`/api/v1/custody-records/${recordId}/handover`)
  const key = new Headers(init?.headers).get('Idempotency-Key')
  expect(key).toBeTruthy()
  expect(JSON.parse(String(init?.body))).toEqual({
    claimId: null, verificationMethod: '校园卡+特征核对', recipientChecked: true, secondConfirm: true,
  })
  expect([...storage.values()].map(value => JSON.parse(value))).toEqual([{ key, ...first }])
  vi.resetModules()
  const reloaded = await import('./handover')
  expect(reloaded.recoveryState(userId, recordId)).toBe('pending')
  await expect(reloaded.handover(userId, recordId, first)).rejects.toThrow()
  expect(post).toHaveBeenCalledOnce()
  await expect(reloaded.handover(userId, recordId, 'verify')).resolves.toEqual(result)
  expect(post).toHaveBeenCalledTimes(2)
  expect(post.mock.calls[1][0]).toBe(url)
  expect(post.mock.calls[1][1]).toMatchObject({
    method: 'POST', headers: { 'Idempotency-Key': key }, body: init?.body,
  })
  expect(recoveryState(userId, recordId)).toBeUndefined()
  expect(storage.size).toBe(0)
})

it('isolates pending requests by staff and record, including a cookie changed in another tab', async () => {
  vi.stubGlobal('window', new EventTarget())
  post.mockRejectedValue(new TypeError('connection lost'))
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  currentUser = 'staff-2'
  expect(recoveryState(currentUser, recordId)).toBeUndefined()
  await expect(handover(currentUser, recordId, 'verify')).rejects.toThrow()
  await expect(handover(userId, 'other-record', 'verify')).rejects.toThrow()
  await expect(handover(userId, recordId, 'verify')).rejects.toThrow()
  expect(post).toHaveBeenCalledOnce()
  expect(recoveryState(userId, recordId)).toBe('pending')
})

it('retains the request through timeout and session expiry, then uses fresh CSRF on explicit replay', async () => {
  const events = new EventTarget()
  const expired = vi.fn()
  events.addEventListener('session-expired', expired)
  vi.stubGlobal('window', events)
  post.mockRejectedValueOnce(new DOMException('timeout', 'TimeoutError'))
    .mockResolvedValueOnce(Response.json({ data: result }, { status: 201 }))
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  expect(post.mock.calls[0][1]?.signal).toBeInstanceOf(AbortSignal)
  const key = new Headers(post.mock.calls[0][1]?.headers).get('Idempotency-Key')
  const originalFetch = fetch
  vi.stubGlobal('fetch', () => Response.json({ code: 'AUTH_REQUIRED' }, { status: 401 }))
  await expect(handover(userId, recordId, 'verify')).rejects.toMatchObject({ status: 401 })
  expect(expired).toHaveBeenCalledOnce()
  expect(recoveryState(userId, recordId)).toBe('pending')
  expect(post).toHaveBeenCalledOnce()
  vi.stubGlobal('fetch', (url: string, init: RequestInit) => url === '/api/v1/auth/me'
    ? Response.json({ data: { userId, roles: ['R3'] } }, { headers: { 'X-CSRF-TOKEN': 'fresh' } })
    : originalFetch(url, init))
  await handover(userId, recordId, 'verify')
  expect(post.mock.calls[1][1]?.headers).toMatchObject({ 'Idempotency-Key': key, 'X-CSRF-TOKEN': 'fresh' })
})

it('has already saved the original request when a POST 401 redirects to login', async () => {
  const events = new EventTarget()
  let atRedirect: string | undefined
  events.addEventListener('session-expired', () => { atRedirect = recoveryState(userId, recordId) })
  vi.stubGlobal('window', events)
  post.mockResolvedValueOnce(Response.json({ code: 'AUTH_REQUIRED' }, { status: 401 }))
    .mockResolvedValueOnce(Response.json({ data: result }, { status: 201 }))
  await expect(handover(userId, recordId, first)).rejects.toMatchObject({ status: 401 })
  expect(atRedirect).toBe('pending')
  expect(post).toHaveBeenCalledOnce()
  await expect(handover(userId, recordId, 'verify')).resolves.toEqual(result)
  const original = post.mock.calls[0][1]
  expect(post.mock.calls[1][1]).toMatchObject({ headers: original?.headers, body: original?.body })
})

it('does not replace a corrupt snapshot or submit without durable tab storage', async () => {
  post.mockRejectedValue(new TypeError('connection lost'))
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  const [name] = [...storage.keys()]
  storage.set(name, '{}')
  expect(recoveryState(userId, recordId)).toBe('blocked')
  await expect(handover(userId, recordId, 'verify')).rejects.toThrow()
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  storage.clear()
  vi.spyOn(sessionStorage, 'setItem').mockImplementation(() => { throw new Error('quota') })
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  expect(post).toHaveBeenCalledOnce()
})

it('does not treat an incomplete response, authorization failure or key conflict as confirmation', async () => {
  post.mockResolvedValueOnce(Response.json({ data: { status: 'CLAIMED' } }, { status: 201 }))
    .mockResolvedValueOnce(Response.json({ code: 'OUT_OF_SCOPE' }, { status: 403 }))
    .mockResolvedValueOnce(Response.json({ code: 'IDEMPOTENCY_CONFLICT' }, { status: 409 }))
  await expect(handover(userId, recordId, first)).rejects.toThrow()
  await expect(handover(userId, recordId, 'verify')).rejects.toMatchObject({ status: 403 })
  await expect(handover(userId, recordId, 'verify')).rejects.toMatchObject({ code: 'IDEMPOTENCY_CONFLICT' })
  expect(recoveryState(userId, recordId)).toBe('conflict')
  const key = new Headers(post.mock.calls[0][1]?.headers).get('Idempotency-Key')
  expect(JSON.parse([...storage.values()][0])).toEqual({ ...first, key, conflict: true })
  await expect(handover(userId, recordId, 'verify')).rejects.toThrow('联系管理员')
  await expect(handover(userId, recordId, first)).rejects.toThrow('联系管理员')
  expect(post).toHaveBeenCalledTimes(3)
})

it('does not offer replay for a definitive first-submission rejection', async () => {
  post.mockResolvedValueOnce(Response.json({ code: 'HANDOVER_CONFLICT' }, { status: 409 }))
  await expect(handover(userId, recordId, first)).rejects.toMatchObject({ code: 'HANDOVER_CONFLICT' })
  expect(recoveryState(userId, recordId)).toBeUndefined()
})
