import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { ApiError, request } from './api'

export type Role = 'R2' | 'R3' | 'R4'
export const labels = { R2: '普通用户', R3: '暂存点工作人员', R4: '系统管理员' }
export type Session = {
  userId: string; displayName: string | null; roles: Role[]; authMode: string
}

export const useSession = defineStore('session', () => {
  const user = ref<Session | null>(null)
  const admin = computed(() => user.value?.roles.includes('R4') ?? false)
  const error = ref('')
  async function refresh() {
    error.value = ''
    try {
      user.value = await request<Session>('auth/me')
    } catch (e) {
      user.value = null
      if (!(e instanceof ApiError && e.status === 401)) error.value = '无法连接服务，请稍后重试'
    }
  }
  async function login(identity: string, credential: string) {
    await refresh()
    if (error.value) throw new Error(error.value)
    await request('auth/login', 'POST', { identity, credential })
    await refresh()
    if (!user.value) throw new Error('未能读取登录状态，请检查浏览器 Cookie 设置')
  }
  async function logout() {
    try {
      await request('auth/logout', 'POST')
    } catch (e) {
      if (!(e instanceof ApiError && e.status === 401)) throw e
    }
    user.value = null
  }
  return { user, admin, error, refresh, login, logout }
})
