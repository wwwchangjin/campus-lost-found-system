<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElPagination } from 'element-plus'
import 'element-plus/es/components/pagination/style/css'
import { useList } from './list'
import { labels, type Role } from './session'

interface Entry {
  logId: string; actor: string | null; targetId: string | null; result: string; action: string
  occurredAt: string; detail?: { before?: Role[]; after?: Role[]; reason?: string }
}
const actions: Record<string,string> = {
  ROLE_CHANGED: '角色变更', SYSTEM_LOGIN_LOCKED: '登录锁定', SYSTEM_AUTH_UNAVAILABLE: '身份源不可用',
}
const { items, page, size, total, load, busy, error } = useList<Entry>('admin/audit-logs')
const action = ref('')
const from = ref('')
const to = ref('')
const actor = ref('')
const names = (roles?: Role[]) => roles?.map(r => labels[r]).join('、') || '无'
const iso = (value: string) => value ? new Date(value).toISOString() : ''
onMounted(() => load(1))
</script>

<template>
  <section class="page">
    <span class="kicker">管理工作台 / 历史</span>
    <h1>审计记录</h1>
    <div class="card">
      <form class="filters" @submit.prevent="load(1, { action, actor, from: iso(from), to: iso(to) })">
        <label>动作<select v-model="action">
          <option value="">全部动作</option>
          <option v-for="(name, key) in actions" :key="key" :value="key">{{ name }}</option>
        </select></label>
        <label>操作者<input v-model.trim="actor" placeholder="账户 ID"></label>
        <label>开始时间<input v-model="from" type="datetime-local"></label>
        <label>结束时间<input v-model="to" type="datetime-local"></label>
        <button class="primary">查询</button>
      </form>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-else-if="!items.length">{{ busy ? '正在加载…' : '暂无匹配记录' }}</p>
      <article v-for="log in items" :key="log.logId">
        <strong>{{ actions[log.action] || log.action }}</strong>
        <span class="pill">{{ log.result === 'SUCCESS' ? '成功' : '失败' }}</span>
        <time>{{ new Date(log.occurredAt).toLocaleString('zh-CN') }}</time>
        <p v-if="log.detail?.reason">{{ names(log.detail.before) }} → {{ names(log.detail.after) }} · {{ log.detail.reason }}</p>
        <small>操作者 {{ log.actor || '系统' }} · 目标 {{ log.targetId || '—' }}</small>
      </article>
      <ElPagination v-if="total > size" :total="total" :page-size="size" :current-page="page"
        layout="prev, pager, next" @current-change="load($event)" />
    </div>
  </section>
</template>
