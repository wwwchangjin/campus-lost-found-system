<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElDialog, ElPagination } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/pagination/style/css'
import { request } from './api'
import { type Role, labels, useSession } from './session'
import { useList } from './list'
import { useRouter } from 'vue-router'

interface Account {
  userId: string; displayName: string | null; roles: Role[]; status: string; maskedIdentity: string
}
const { items, page, size, total, load, busy, error } = useList<Account>('admin/users')
const keyword = ref('')
const selected = ref<Account>()
const roles = ref<Role[]>([])
const dialog = ref(false)
const saving = ref(false)
const reason = ref('')
const message = ref('')
const router = useRouter()
const session = useSession()
onMounted(() => load(1))

function edit(user: Account) {
  selected.value = user
  roles.value = [...user.roles]
  reason.value = ''
  message.value = ''
  dialog.value = true
}
async function save() {
  if (!selected.value || saving.value) return
  saving.value = true
  try {
    await request('admin/users/' + selected.value.userId + '/roles', 'PUT',
      { roles: roles.value, reason: reason.value.trim() })
    dialog.value = false
    await session.refresh()
    if (!session.admin) await router.replace('/')
    else await load(page.value)
  } catch (e) {
    message.value = e instanceof Error ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="page">
    <span class="kicker">管理工作台 / 账户</span>
    <h1>角色管理</h1>
    <div class="card">
      <form class="filters" @submit.prevent="load(1, { keyword })">
        <input v-model="keyword" aria-label="搜索用户" placeholder="输入姓名或账号">
        <button class="primary">搜索</button>
      </form>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-else-if="!items.length">{{ busy ? '正在加载…' : '未找到匹配账号' }}</p>
      <div v-for="u in items" :key="u.userId" class="row">
        <div><strong>{{ u.displayName || '未设置姓名' }}</strong><small>{{ u.maskedIdentity }}</small></div>
        <div><span v-for="r in u.roles" :key="r" class="pill">{{ labels[r] }}</span></div>
        <button class="plain" @click="edit(u)">调整角色</button>
      </div>
      <ElPagination v-if="total > size" :total="total" :page-size="size" :current-page="page"
        layout="prev, pager, next" @current-change="load($event)" />
    </div>
    <ElDialog v-model="dialog" title="调整角色" width="min(440px, 94vw)" :close-on-click-modal="false">
      <form @submit.prevent="save">
        <p>{{ selected?.displayName }} · {{ selected?.maskedIdentity }}</p>
        <fieldset>
          <legend>变更后的权限</legend>
          <label v-for="(name, role) in labels" :key="role" class="choice">
            <input v-model="roles" type="checkbox" :value="role"> {{ name }}
          </label>
        </fieldset>
        <label>变更理由<input v-model="reason" maxlength="500" required placeholder="理由将写入审计记录"></label>
        <p v-if="message" role="alert">{{ message }}</p>
        <button class="primary" :disabled="!roles.length || !reason.trim() || saving">确认变更</button>
      </form>
    </ElDialog>
  </section>
</template>
