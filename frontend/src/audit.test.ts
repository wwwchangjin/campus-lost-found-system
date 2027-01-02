import { describe, expect, it } from 'vitest'
import { AUDIT_ACTION_LABELS, auditActionLabel } from './audit'

describe('audit action labels', () => {
  it('covers all audit actions currently written by the backend', () => {
    expect(Object.keys(AUDIT_ACTION_LABELS).sort()).toEqual([
      'EVIDENCE_LIST', 'EVIDENCE_READ', 'LOST_POST_UPDATED', 'ROLE_CHANGED',
      'SYSTEM_AUTH_UNAVAILABLE', 'SYSTEM_LOGIN_LOCKED',
    ])
  })

  it('falls back to the raw code for unknown future actions', () => {
    expect(auditActionLabel('LOST_POST_UPDATED')).toBe('寻物信息更新')
    expect(auditActionLabel('FUTURE_ACTION')).toBe('FUTURE_ACTION')
  })
})
