<script setup lang="ts">
import { labels, useSession } from './session'
const session = useSession()
</script>

<template>
  <section v-if="session.user" class="page">
    <span class="kicker">我的账户</span>
    <h1>你好，{{ session.user.displayName || '校园用户' }}</h1>
    <div class="card">
      <h2>当前权限</h2>
      <span v-for="role in session.user.roles" :key="role" class="pill">{{ labels[role] }}</span>
      <p>{{ session.user.authMode === 'PASSWORD' ? '本地开发账户 · 仅使用合成数据' : '校园身份认证' }}</p>
      <div v-if="session.admin" class="links">
        <RouterLink to="/admin/users">管理用户角色 →</RouterLink>
        <RouterLink to="/admin/audit">查看审计记录 →</RouterLink>
      </div>
    </div>
  </section>
</template>
