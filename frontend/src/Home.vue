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
      <div class="links">
        <RouterLink to="/items">公开检索 →</RouterLink>
        <RouterLink to="/guidance">证明指引 →</RouterLink>
        <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/lost">发布寻物 →</RouterLink>
        <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/found">登记拾物 →</RouterLink>
        <RouterLink v-if="session.user.roles.includes('R2')" to="/posts/mine">我的寻物 →</RouterLink>
        <RouterLink v-if="session.admin" to="/admin/users">管理用户角色 →</RouterLink>
        <RouterLink v-if="session.admin" to="/admin/audit">查看审计记录 →</RouterLink>
      </div>
    </div>
  </section>
  <section v-else class="page">
    <span class="kicker">校园失物招领</span>
    <h1>先找一找，也许它正在等你。</h1>
    <div class="card">
      <p>公开检索无需登录即可查看已公开的寻物与招领信息；发布信息和本人维护需要登录校园账户。</p>
      <div class="links">
        <RouterLink class="plain" to="/items">进入公开检索</RouterLink>
        <RouterLink class="plain" to="/guidance">查看归属证明指引</RouterLink>
        <RouterLink class="plain" to="/login">登录账户</RouterLink>
      </div>
    </div>
  </section>
</template>
