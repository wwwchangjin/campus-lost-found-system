import { expect, it } from 'vitest'
import { apiPath } from './api'

it('keeps API requests under the same origin', () => {
  expect(apiPath('/auth/me')).toBe('/api/v1/auth/me')
  expect(apiPath('auth/me')).toBe('/api/v1/auth/me')
})
