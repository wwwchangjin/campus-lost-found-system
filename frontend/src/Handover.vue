<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import { ApiError, request } from './api'

interface CustodyItem {
  custodyRecordId: string
  registrationNo: string
  itemName: string
  status: string
  canHandover: boolean
  verificationMethod: string | null
  handedOverAt: string | null
  handedOverBy: string | null
}
const items = ref<CustodyItem[]>([])
const selected = ref<CustodyItem>()
const visible = ref(false)
const checked = ref(false)
const delivered = ref(false)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const message = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await request<CustodyItem[]>('custody-records/handover-summaries')
  } catch (e) {
    items.value = []
    error.value = e instanceof ApiError ? e.message : '无法读取本点登记，请稍后刷新。'
  } finally {
    loading.value = false
  }
}
onMounted(load)

function open(item: CustodyItem) {
  selected.value = item
  checked.value = delivered.value = false
  message.value = ''
  visible.value = true
}

async function submit() {
  const item = selected.value
  if (!item?.canHandover || !item.verificationMethod || saving.value || !checked.value || !delivered.value) return
  saving.value = true
  try {
    await request(`custody-records/${item.custodyRecordId}/handover`, 'POST', {
      claimId: null, verificationMethod: item.verificationMethod, recipientChecked: true, secondConfirm: true,
    }, { idempotencyKey: crypto.randomUUID() })
    message.value = `${item.registrationNo} 已登记交付。`
  } catch (e) {
    message.value = e instanceof ApiError ? e.message : '交付结果暂未确认，请先核实记录，切勿重复交付。'
  } finally {
    visible.value = false
    await load()
    saving.value = false
  }
}
</script>

<template>
  <section class="page handover">
    <span class="kicker">暂存点工作台</span>
    <h1>实物交付</h1>
    <div class="card">
      <div class="heading">
        <h2>本点登记</h2>
        <button class="plain" :disabled="loading || saving" @click="load">刷新</button>
      </div>
      <p>核验通过后仍为已入库。请在实物交给领取人后，再登记交付。</p>
      <p v-if="message" role="status">{{ message }}</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-else-if="!items.length">{{ loading ? '正在读取登记…' : '本点暂无登记' }}</p>
      <article v-for="item in items" :key="item.custodyRecordId">
        <div>
          <small>{{ item.registrationNo }}</small>
          <strong>{{ item.itemName }}</strong>
          <span class="pill">{{ item.status === 'CLAIMED' ? '已领取' : item.status === 'IN_STORAGE' ? '已入库' : '暂停交付' }}</span>
          <template v-if="item.status === 'CLAIMED'">
            <time v-if="item.handedOverAt" :datetime="item.handedOverAt">交付时间：{{ new Date(item.handedOverAt).toLocaleString('zh-CN') }}</time>
            <small>经手人：{{ item.handedOverBy }}</small>
          </template>
          <small v-else-if="item.canHandover">现场核验通过 · {{ item.verificationMethod }}</small>
          <small v-else>暂不可交付，请核实核验结果及登记状态。</small>
        </div>
        <button v-if="item.canHandover && item.verificationMethod && item.status === 'IN_STORAGE'"
          class="plain" :disabled="saving || loading" @click="open(item)">登记交付</button>
      </article>
    </div>
    <ElDialog v-model="visible" title="确认实物交付" width="min(440px, 94vw)" :close-on-click-modal="false"
      :close-on-press-escape="!saving" :show-close="!saving">
      <form v-if="selected" @submit.prevent="submit">
        <strong>{{ selected.itemName }} · {{ selected.registrationNo }}</strong>
        <p>核验方式：{{ selected.verificationMethod }}。确认后将记录经手人和时间，不能再次交付。</p>
        <label class="choice"><input v-model="checked" type="checkbox" :disabled="saving">已核对领取人身份</label>
        <label class="choice"><input v-model="delivered" type="checkbox" :disabled="saving">实物已交给领取人</label>
        <button class="primary" :disabled="!checked || !delivered || saving">{{ saving ? '正在提交…' : '确认已交付' }}</button>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.handover { max-width: 840px }
.heading, article { display:flex; gap:14px; align-items:center; justify-content:space-between; flex-wrap:wrap }
.heading h2, article small:first-child { margin:0 }
article small:first-child { margin-bottom:6px; font-variant-numeric:tabular-nums }
article > div { min-width:0 }
[role=status] { color:#12574e; font-weight:600 }
</style>
