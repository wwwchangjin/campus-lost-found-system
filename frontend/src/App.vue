<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useSession } from './session'

const session = useSession()
const router = useRouter()
const message = ref('')
async function leave() {
  try {
    await session.logout()
    message.value = ''
    await router.replace('/login')
  } catch {
    message.value = '退出失败，请刷新后重试'
  }
}
</script>

<template>
  <header>
    <div class="bar">
      <RouterLink class="brand" to="/">
        <svg width="34" height="34" viewBox="0 0 36 36" fill="none" aria-hidden="true">
          <rect width="36" height="36" rx="11" fill="#12574e"/>
          <path d="M9 13h18v12H9zM14 13v-3h8v3m-13 5q9 4 18 0" stroke="#fff" stroke-width="1.9" stroke-linejoin="round"/>
          <rect x="16" y="18" width="4" height="5" rx="1" fill="#ffc363"/>
        </svg>
        校园失物招领
      </RouterLink>
      <nav>
        <RouterLink to="/items">公开检索</RouterLink>
        <RouterLink to="/guidance">证明指引</RouterLink>
        <template v-if="session.user">
          <RouterLink to="/">我的账户</RouterLink>
          <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/lost">发布寻物</RouterLink>
          <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/found">登记拾物</RouterLink>
          <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/mine">我的寻物</RouterLink>
          <RouterLink v-if="session.admin" to="/admin/users">角色管理</RouterLink>
          <RouterLink v-if="session.admin" to="/admin/audit">审计记录</RouterLink>
        </template>
      </nav>
      <template v-if="session.user">
        <button class="plain" @click="leave">退出登录</button>
      </template>
      <RouterLink v-else class="plain" to="/login">登录</RouterLink>
    </div>
  </header>
  <p v-if="message" role="alert">{{ message }}</p>
  <main><RouterView :key="$route.path" /></main>
</template>
