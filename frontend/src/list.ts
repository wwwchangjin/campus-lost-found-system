import { ref, shallowRef } from 'vue'
import { request } from './api'

interface Page<T> { items: T[]; total: number }
export function useList<T>(path: string) {
  const items = shallowRef<T[]>([])
  const page = ref(1)
  const size = 10
  const total = ref(0)
  const error = ref('')
  const busy = ref(false)
  let query = ''
  let latest = 0
  async function load(next: number, filters?: Record<string, string>) {
    if (filters) query = new URLSearchParams(Object.entries(filters).filter(([,v]) => v)).toString()
    const current = ++latest
    busy.value = true
    error.value = ''
    items.value = []
    try {
      const result = await request<Page<T>>(`${path}?page=${next}&pageSize=${size}&${query}`)
      if (current !== latest) return
      page.value = next
      total.value = result.total
      items.value = result.items
    } catch (e) {
      if (current === latest) {
        error.value = e instanceof Error ? e.message : '读取失败'
        total.value = 0
        page.value = 1
      }
    } finally {
      if (current === latest) busy.value = false
    }
  }
  return { items, page, size, total, load, error, busy }
}
