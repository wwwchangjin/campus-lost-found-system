import { afterEach, expect, it, vi } from 'vitest'
import { apiPath, request } from './api'

it('keeps API requests under the same origin', () => {
  expect(apiPath('/auth/me')).toBe('/api/v1/auth/me')
  expect(apiPath('auth/me')).toBe('/api/v1/auth/me')
})


afterEach(() => vi.unstubAllGlobals())

it('obtains a CSRF token even from an anonymous session and sends it on writes', async () => {
  const fetch = vi.fn()
    .mockResolvedValueOnce(Response.json({code: 'AUTH_REQUIRED', message: '请先登录'}, {
      status: 401, headers: { 'X-CSRF-TOKEN': 'example' },
    }))
    .mockResolvedValueOnce(new Response(null, {status: 204}))
  vi.stubGlobal('fetch', fetch)
  await expect(request('auth/me')).rejects.toMatchObject({ status: 401, code: 'AUTH_REQUIRED' })
  await expect(request('auth/logout','POST')).resolves.toBeUndefined()
  expect(fetch.mock.calls[1][1].headers['X-CSRF-TOKEN']).toBe('example')
})

it('never retries a rejected mutation automatically', async () => {
  const fetch = vi.fn().mockResolvedValue(Response.json({code:'LAST_ADMIN',message:'不能撤销'}, {status:409}))
  vi.stubGlobal('fetch',fetch)
  await expect(request('admin/users/1/roles','PUT',{roles:['R2']})).rejects.toMatchObject({code:'LAST_ADMIN'})
  expect(fetch).toHaveBeenCalledOnce()
})

it('sends a handover key only on the explicitly keyed request', async () => {
  const fetch = vi.fn().mockImplementation(() => Promise.resolve(Response.json({data:{}})))
  vi.stubGlobal('fetch', fetch)
  const key = crypto.randomUUID()
  await request('custody-records/1/handover', 'POST', {secondConfirm:true}, { idempotencyKey: key })
  await request('auth/me')
  expect(fetch.mock.calls[0][1].headers['Idempotency-Key']).toBe(key)
  expect(fetch.mock.calls[1][1].headers).not.toHaveProperty('Idempotency-Key')
})
