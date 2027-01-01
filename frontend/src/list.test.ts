import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Mock } from 'vitest'
import { request } from './api'
import { useList } from './list'

vi.mock('./api', () => ({ request: vi.fn() }))

const mockedRequest = request as unknown as Mock

describe('useList', () => {
  beforeEach(() => mockedRequest.mockReset())

  it('resets total and page when a reload fails', async () => {
    mockedRequest.mockResolvedValueOnce({ items: [{ id: 'one' }], total: 25 })
    const list = useList<{ id: string }>('public/items')
    await list.load(1, { keyword: '伞' })
    expect(list.total.value).toBe(25)
    expect(list.page.value).toBe(1)

    mockedRequest.mockRejectedValueOnce(new Error('服务暂不可用'))
    await list.load(2, { keyword: '钥匙' })

    expect(list.error.value).toBe('服务暂不可用')
    expect(list.items.value).toEqual([])
    expect(list.total.value).toBe(0)
    expect(list.page.value).toBe(1)
    expect(list.busy.value).toBe(false)
  })
})
