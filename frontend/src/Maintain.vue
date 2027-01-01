<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ApiError, request } from './api'

const labels = { SEARCHING:'寻找中', FOUND:'已找回', CLOSED:'已关闭' }
type Status = keyof typeof labels
type Row = { id:string; summary:string; category:string; status:Status; updatedAt:string }
type Detail = Row & { version:number }
type Listing = { items:Row[]; hasNext:boolean }
const listing = ref<Listing>()
const page = ref(1)
const selected = ref<Detail>()
const draft = ref('')
const state = ref<Status>('SEARCHING')
const error = ref('')
const notice = ref('')
const busy = ref(false)
const conflict = ref(false)

function fail(e:unknown) {
  error.value = e instanceof Error ? e.message : '无法连接服务，请稍后再试'
}
async function load(n:number) {
  busy.value = true
  error.value = ''
  try {
    listing.value = await request<Listing>('lost-posts?page=' + n)
    page.value = n
  } catch (e) { fail(e) }
  finally { busy.value = false }
}
async function openPost(id:string) {
  busy.value = true
  error.value = notice.value = ''
  try {
    const post = await request<Detail>('public/items/' + id)
    if (!Number.isInteger(post.version)) throw new Error('只有发布者可以编辑此记录')
    selected.value = post
    draft.value = post.summary
    state.value = post.status
    conflict.value = false
  } catch (e) { fail(e) }
  finally { busy.value = false }
}
async function save() {
  const post = selected.value
  if (!post || busy.value || conflict.value) return
  busy.value = true
  error.value = ''
  try {
    await request('lost-posts/' + post.id, 'PATCH', {
      version:post.version, description:draft.value.trim(), status:state.value,
    })
    selected.value = undefined
    notice.value = '保存成功 · ' + labels[state.value]
    await load(1)
  } catch (e) {
    conflict.value = e instanceof ApiError && e.code === 'VERSION_CONFLICT'
    fail(e)
  } finally { busy.value = false }
}
onMounted(() => load(1))
</script>

<template>
  <section class="page post-page">
    <span class="kicker">我的账户</span>
    <h1>{{ selected ? '维护寻物信息' : '我的寻物' }}</h1>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <form v-if="selected" class="card" @submit.prevent="save">
      <span class="pill">{{ selected.category }}</span>
      <label>公开描述<textarea required :disabled="busy" v-model="draft" maxlength="1000" rows="5"></textarea></label>
      <small>请勿填写完整学号、证件号、联系方式或密码。</small>
      <label>寻找状态<select v-model="state" :disabled="busy || selected.status !== 'SEARCHING'">
        <option v-for="(label,key) in labels" :key="key" :value="key">{{ label }}</option>
      </select></label>
      <p v-if="state !== 'SEARCHING'">已找回或关闭后将退出默认检索，目前不支持重开。</p>
      <button v-if="conflict" type="button" class="plain" :disabled="busy" @click="openPost(selected.id)">放弃本地草稿，读取最新版本</button>
      <button class="primary" :disabled="busy || conflict || !draft.trim() || (draft.trim() === selected.summary && state === selected.status)">保存修改</button>
      <button type="button" class="plain" :disabled="busy" @click="selected = undefined; error = ''">返回列表</button>
    </form>
    <div v-else class="card">
      <p v-if="busy">读取中…</p>
      <p v-if="listing && !listing.items.length">暂无寻物记录。<RouterLink to="/posts/lost">发布寻物信息 →</RouterLink></p>
      <article v-for="item in listing?.items" :key="item.id">
        <span class="pill">{{ labels[item.status] }}</span> {{ item.category }}
        <p class="preview">{{ item.summary }}</p>
        <small>更新于 {{ new Date(item.updatedAt).toLocaleString() }}</small>
        <button class="plain" :disabled="busy" @click="openPost(item.id)">编辑</button>
      </article>
      <div class="links">
        <button v-if="page > 1" class="plain" :disabled="busy" @click="load(page-1)">上一页</button>
        <button v-if="listing?.hasNext" class="plain" :disabled="busy" @click="load(page+1)">下一页</button>
        <button v-if="error" class="plain" :disabled="busy" @click="load(page)">重新加载</button>
      </div>
    </div>
  </section>
</template>
