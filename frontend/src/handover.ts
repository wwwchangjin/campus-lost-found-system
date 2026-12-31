import { ApiError, request } from './api'
import type { Session } from './session'

type Confirmation = { verificationMethod: string }
export type HandoverAction = Confirmation | 'verify'
type Pending = Confirmation & { key: string; conflict?: true }
export interface HandoverResult {
  handoverId: string
  custodyRecordId: string
  status: 'CLAIMED'
  handedOverAt: string
  handedOverBy: string
}

const slot = (userId: string, recordId: string) => `handover:v1:${userId}:${recordId}`

function read(name: string): Pending | undefined {
  const raw = sessionStorage.getItem(name)
  if (raw === null) return
  const value = JSON.parse(raw)
  if (typeof value?.key !== 'string' || !/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(value.key)
      || typeof value.verificationMethod !== 'string' || !value.verificationMethod.trim()) {
    throw new Error('原请求不可读。')
  }
  return value
}

export function recoveryState(userId: string, recordId: string) {
  try {
    const snapshot = read(slot(userId, recordId))
    if (snapshot?.conflict) return 'conflict'
    return snapshot ? 'pending' : undefined
  } catch {
    return 'blocked'
  }
}

// 同一浏览器的其他标签页可能已切换账号。发出原键之前重新确认身份并取得当前 CSRF。
async function checkOperator(userId: string, signal: AbortSignal) {
  try {
    const user = await request<Session>('auth/me', 'GET', undefined, { signal })
    if (user.userId !== userId || !user.roles.includes('R3')) {
      throw new ApiError(401, 'SESSION_CHANGED', '请使用原工作人员账号重新登录。')
    }
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) window.dispatchEvent(new Event('session-expired'))
    throw e
  }
}

export async function handover(userId: string, recordId: string, action: HandoverAction) {
  const name = slot(userId, recordId)
  let pending = read(name)
  if (pending?.conflict) throw new Error('请联系管理员核对经手记录，切勿换键重交。')
  if (action !== 'verify') {
    if (pending) throw new Error('请先核实原结果。')
    pending = { key: crypto.randomUUID(), verificationMethod: action.verificationMethod }
    sessionStorage.setItem(name, JSON.stringify(pending))
  }
  if (!pending) throw new Error('未找到原交付请求。')

  const signal = AbortSignal.timeout(15000)
  await checkOperator(userId, signal)
  try {
    // v1 只保存可变字段。两次请求都显式发送 claimId: null，不从最新登记补全载荷。
    const result = await request<HandoverResult>(`custody-records/${recordId}/handover`, 'POST', {
      claimId: null, verificationMethod: pending.verificationMethod, recipientChecked: true, secondConfirm: true,
    }, { idempotencyKey: pending.key, signal })
    if (result?.status !== 'CLAIMED' || result.custodyRecordId !== recordId || result.handedOverBy !== userId
        || !result.handoverId || !result.handedOverAt) throw new Error('交付结果不完整。')
    sessionStorage.removeItem(name)
    return result
  } catch (e) {
    if (e instanceof ApiError && e.code === 'IDEMPOTENCY_CONFLICT') {
      sessionStorage.setItem(name, JSON.stringify({ ...pending, conflict: true }))
    }
    // 仅首次提交的明确业务拒绝可解除锁定；核实失败不能否定之前的成功。
    if (action !== 'verify' && e instanceof ApiError && [409, 422].includes(e.status) && [
      'HANDOVER_CONFLICT', 'ALREADY_CLAIMED', 'BLOCKED_BY_DISPUTE', 'BLOCKED_BY_APPLICATION',
      'ALREADY_DISPOSED', 'NOT_VERIFIED', 'VALIDATION_FAILED',
    ].includes(e.code)) sessionStorage.removeItem(name)
    throw e
  }
}
