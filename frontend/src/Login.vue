<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useSession } from './session'
import Illustration from './Illustration.vue'

const session = useSession()
const router = useRouter()
const identity = ref('')
const password = ref('')
const busy = ref(false)
const message = ref('')
async function submit() {
  if (busy.value) return
  busy.value = true
  message.value = ''
  try {
    await session.login(identity.value.trim(), password.value)
    await router.replace('/')
  } catch (e) {
    message.value = e instanceof Error ? e.message : '登录失败，请重试'
  } finally {
    password.value = ''
    busy.value = false
  }
}
</script>

<template>
  <section class="login">
    <div class="scene">
      <span class="kicker">CAMPUS &nbsp; / &nbsp; LOST &amp; FOUND</span>
      <h1>让遗失的物品<br>重新找到主人。</h1>
      <Illustration />
    </div>
    <form @submit.prevent="submit">
      <h2>登录账户</h2>
      <p>使用分配给你的账号和口令登录。</p>
      <label>账号<input v-model="identity" autocomplete="username" placeholder="请输入账号" required maxlength="128"></label>
      <label>口令<input v-model="password" autocomplete="current-password" type="password" placeholder="请输入口令" required></label>
      <p v-if="message || session.error" role="alert">{{ message || session.error }}</p>
      <button class="primary" :disabled="busy">{{ busy ? '正在验证…' : '登录' }}</button>
      <small>公共设备使用完毕后，请及时退出登录。</small>
    </form>
  </section>
</template>
