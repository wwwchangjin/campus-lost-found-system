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
