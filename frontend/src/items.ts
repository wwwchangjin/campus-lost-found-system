export type ItemKind = 'lost' | 'found'

export interface PublicCustody {
  state: string
  stateUpdatedAt?: string | null
  storagePoint?: string | null
  pickupLocation?: string | null
  serviceHours?: string | null
  pickupHint?: string | null
}

export interface PublicItem {
  id: string
  type: ItemKind
  category: string
  time: string
  location: string
  summary: string
  status: string
  updatedAt: string
  custody?: PublicCustody
  version?: number
  images?: string[]
}

export interface SearchForm {
  type: string
  category: string
  keyword: string
  location: string
  from: string
  to: string
  sort: string
}

export const CATEGORIES = ['生活用品', '证件', '电子产品', '随身', '学习', '其他']

const STATUS_LABELS: Record<string, string> = {
  SEARCHING: '寻找中',
  FOUND: '已找回',
  CLOSED: '已关闭',
  TAKEN_DOWN: '已下架',
  PUBLISHED: '已发布',
  PENDING_VERIFY: '待核实',
}

const CUSTODY_LABELS: Record<string, string> = {
  NOT_RECEIVED: '未确认接收',
  IN_STORAGE: '已入库',
  DISPUTED: '争议待复核',
  CLAIMED: '已领取',
  DISPOSED: '已处置',
}

export function kindLabel(kind: string): string {
  return kind === 'lost' ? '寻物' : kind === 'found' ? '招领' : kind
}

export function statusLabel(status: string): string {
  return STATUS_LABELS[status] ?? status
}

export function custodyLabel(state?: string | null): string {
  return (state && CUSTODY_LABELS[state]) || '状态待核实'
}

/** 是否显示领取指引由当前保管状态决定，与“状态多久未更新”分开判断。 */
export function pickupGuidanceAvailable(state?: string | null): boolean {
  return state === 'IN_STORAGE'
}

export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  })
}

/** 日期输入（yyyy-mm-dd）转当地当天起止的 ISO 时间，供后端 OffsetDateTime 解析。 */
export function startOfDay(date: string): string | undefined {
  if (!date) return undefined
  const value = new Date(date + 'T00:00:00')
  return Number.isNaN(value.getTime()) ? undefined : value.toISOString()
}

export function endOfDay(date: string): string | undefined {
  if (!date) return undefined
  const value = new Date(date + 'T23:59:59.999')
  return Number.isNaN(value.getTime()) ? undefined : value.toISOString()
}

export function buildSearchParams(form: SearchForm): Record<string, string> {
  const params: Record<string, string> = {}
  if (form.type.trim()) params.type = form.type.trim()
  if (form.category.trim()) params.category = form.category.trim()
  if (form.keyword.trim()) params.keyword = form.keyword.trim()
  if (form.location.trim()) params.location = form.location.trim()
  const from = startOfDay(form.from)
  const to = endOfDay(form.to)
  if (from) params.from = from
  if (to) params.to = to
  if (form.sort.trim()) params.sort = form.sort.trim()
  return params
}

/** 详情展示的“7 天提醒”为拟议阈值；只做提示，不改变任何业务状态。 */
/** 详情页请求序号：只允许最新一次请求回写页面状态。 */
export function createLatestRequestSequencer() {
  let sequence = 0
  return {
    begin: () => ++sequence,
    isCurrent: (token: number) => token === sequence,
  }
}

export function isStaleState(stateUpdatedAt: string | null | undefined, now = Date.now()): boolean {
  if (!stateUpdatedAt) return false
  const time = Date.parse(stateUpdatedAt)
  if (Number.isNaN(time)) return false
  return now - time > 7 * 24 * 60 * 60 * 1000
}
