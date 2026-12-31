import { describe, expect, it } from 'vitest'
import {
  buildSearchParams, createLatestRequestSequencer, custodyLabel, endOfDay, formatDateTime, isStaleState, kindLabel,
  pickupGuidanceAvailable, startOfDay, statusLabel,
} from './items'

describe('public item view helpers', () => {
  it('maps item kinds, statuses and custody states to Chinese labels', () => {
    expect(kindLabel('lost')).toBe('寻物')
    expect(kindLabel('found')).toBe('招领')
    expect(statusLabel('SEARCHING')).toBe('寻找中')
    expect(statusLabel('PENDING_VERIFY')).toBe('待核实')
    expect(statusLabel('UNKNOWN')).toBe('UNKNOWN')
    expect(custodyLabel('NOT_RECEIVED')).toBe('未确认接收')
    expect(custodyLabel('IN_STORAGE')).toBe('已入库')
    expect(custodyLabel(undefined)).toBe('状态待核实')
  })

  it('builds only non-empty public filters and sends ISO time bounds for dates', () => {
    const params = buildSearchParams({
      type: 'found', category: '证件', keyword: ' 校园卡 ', location: '', from: '2026-12-30', to: '2026-12-30',
      sort: 'time,desc',
    })
    expect(params).toMatchObject({ type: 'found', category: '证件', keyword: '校园卡', sort: 'time,desc' })
    expect(params.location).toBeUndefined()
    expect(params.from).toBeTruthy()
    expect(params.to).toBeTruthy()
    expect(Date.parse(params.from)).toBeLessThan(Date.parse(params.to))
    expect(Date.parse(params.from)).toBeLessThanOrEqual(Date.parse(startOfDay('2026-12-30')!))
    expect(Date.parse(params.to)).toBeGreaterThanOrEqual(Date.parse(endOfDay('2026-12-30')!))
    expect(buildSearchParams({ type: '', category: '', keyword: '', location: '', from: '', to: '', sort: '' })).toEqual({})
  })

  it('flags state timestamps older than the proposed seven-day reminder threshold', () => {
    const now = Date.UTC(2026, 11, 31)
    const sevenDays = 7 * 24 * 60 * 60 * 1000
    expect(isStaleState(new Date(now - 8 * 24 * 60 * 60 * 1000).toISOString(), now)).toBe(true)
    expect(isStaleState(new Date(now - sevenDays - 1).toISOString(), now)).toBe(true)
    expect(isStaleState(new Date(now - sevenDays).toISOString(), now)).toBe(false)
    expect(isStaleState(new Date(now - 6 * 24 * 60 * 60 * 1000).toISOString(), now)).toBe(false)
    expect(isStaleState(null, now)).toBe(false)
    expect(isStaleState('not-a-date', now)).toBe(false)
  })

  it('shows pickup guidance only for IN_STORAGE, independently of staleness', () => {
    expect(pickupGuidanceAvailable('IN_STORAGE')).toBe(true)
    for (const state of ['NOT_RECEIVED', 'DISPUTED', 'CLAIMED', 'DISPOSED', null, undefined]) {
      expect(pickupGuidanceAvailable(state)).toBe(false)
    }
    // Old stateUpdatedAt yields a stale reminder even when pickup guidance is not available.
    const now = Date.UTC(2026, 11, 31, 12)
    const oldState = new Date(now - 8 * 24 * 60 * 60 * 1000).toISOString()
    for (const state of ['DISPUTED', 'CLAIMED', 'DISPOSED', 'NOT_RECEIVED']) {
      expect(isStaleState(oldState, now)).toBe(true)
      expect(pickupGuidanceAvailable(state)).toBe(false)
    }
  })

  it('ignores an older detail response that resolves after a newer one', async () => {
    const requests = createLatestRequestSequencer()
    const applied: string[] = []
    let resolveOlder!: (value: string) => void
    const older = new Promise<string>((resolve) => { resolveOlder = resolve })
    const load = async (response: Promise<string>, label: string) => {
      const token = requests.begin()
      const resolved = await response
      if (requests.isCurrent(token)) applied.push(label)
    }
    const olderLoad = load(older, 'older')
    await load(Promise.resolve('newer'), 'newer')
    resolveOlder('older')
    await olderLoad
    expect(applied).toEqual(['newer'])
  })

  it('keeps an unparseable date text instead of throwing', () => {
    expect(formatDateTime('not-a-date')).toBe('not-a-date')
    expect(formatDateTime(null)).toBe('—')
  })
})
