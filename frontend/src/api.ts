export const apiPath = (path: string) => '/api/v1/' + path.replace(/^\/+/, '')

export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string) {
    super(message)
  }
}

let csrf = ''
export async function request<T>(path: string, method = 'GET', data?: unknown,
    options: { idempotencyKey?: string; signal?: AbortSignal } = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (method !== 'GET') headers['X-CSRF-TOKEN'] = csrf
  if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey
  if (data) headers['Content-Type'] = 'application/json'
  const response = await fetch(apiPath(path), {
    method, headers, signal: options.signal, credentials: 'same-origin', body: JSON.stringify(data),
  })
  const token = response.headers.get('X-CSRF-TOKEN')
  if (token) csrf = token
  if (response.status === 204) return undefined as T
  const envelope = await response.json().catch(() => null)
  if (!response.ok || !envelope) {
    if (response.status === 401 && path !== 'auth/login' && path !== 'auth/me') {
      window.dispatchEvent(new Event('session-expired'))
    }
    throw new ApiError(response.status, envelope?.code || 'NETWORK_ERROR',
      envelope?.message || '服务暂不可用，请稍后再试')
  }
  return envelope.data as T
}
