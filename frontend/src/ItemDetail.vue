<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { apiPath, request } from './api'
import {
  createLatestRequestSequencer, custodyLabel, formatDateTime, isStaleState, kindLabel, pickupGuidanceAvailable,
  statusLabel, type PublicCustody, type PublicItem,
} from './items'

const route = useRoute()
const item = ref<PublicItem | null>(null)
const error = ref('')
const loading = ref(false)

const NO_CUSTODY: PublicCustody = { state: '' }
const custody = computed<PublicCustody>(() => item.value?.custody ?? NO_CUSTODY)
const hasCustody = computed(() => Boolean(item.value?.custody))
const stale = computed(() => isStaleState(custody.value.stateUpdatedAt))
const pickupAvailable = computed(() => pickupGuidanceAvailable(custody.value.state))

const requests = createLatestRequestSequencer()

function imagePath(fileId: string): string {
  return apiPath(`files/${encodeURIComponent(fileId)}/content`)
}

async function load() {
  const requestToken = requests.begin()
  loading.value = true
  error.value = ''
  item.value = null
  try {
    const id = encodeURIComponent(String(route.params.id))
    const result = await request<PublicItem>(`public/items/${id}`)
    if (requests.isCurrent(requestToken)) item.value = result
  } catch (e) {
    if (requests.isCurrent(requestToken)) {
      error.value = e instanceof Error ? e.message : '读取失败，请稍后重试'
    }
  } finally {
    if (requests.isCurrent(requestToken)) loading.value = false
  }
}

onMounted(load)
watch(() => route.params.id, load)
</script>

<template>
  <section class="page">
    <p><RouterLink to="/items">← 返回公开检索</RouterLink></p>
    <p v-if="loading">正在加载…</p>
    <p v-else-if="error" role="alert">{{ error }}</p>
    <div v-else-if="item" class="card">
      <span class="kicker">{{ kindLabel(item.type) }} · {{ item.category }}</span>
      <h1>{{ item.summary }}</h1>
      <div v-if="item.images?.length" class="item-images">
        <img v-for="(fileId, index) in item.images" :key="fileId" :src="imagePath(fileId)"
          :alt="`物品配图 ${index + 1}`" loading="lazy">
      </div>
      <p>地点：{{ item.location || '地点未提供' }}</p>
      <p>发生时间：{{ formatDateTime(item.time) }}　更新于：{{ formatDateTime(item.updatedAt) }}</p>
      <span class="pill">{{ statusLabel(item.status) }}</span>

      <div class="custody">
        <h2>暂存与领取</h2>
        <template v-if="hasCustody">
          <span class="pill">{{ custodyLabel(custody.state) }}</span>
          <p v-if="custody.stateUpdatedAt">状态更新时间：{{ formatDateTime(custody.stateUpdatedAt) }}</p>
          <p v-if="stale" class="notice">状态可能已变化，请查询已核实的暂存点服务信息。</p>
          <template v-if="pickupAvailable">
            <p v-if="custody.storagePoint">暂存点：{{ custody.storagePoint }}</p>
            <p v-if="custody.pickupLocation">领取地点：{{ custody.pickupLocation }}</p>
            <p v-if="custody.serviceHours">服务时段：{{ custody.serviceHours }}</p>
            <p v-else>服务时段待核实</p>
            <p v-if="custody.pickupHint">{{ custody.pickupHint }}</p>
          </template>
          <p v-else-if="custody.state === 'DISPUTED'">当前存在未结争议，暂停交付，不提供领取指引。</p>
          <p v-else-if="custody.state === 'CLAIMED'">物品已领取，当前不提供领取指引。</p>
          <p v-else-if="custody.state === 'DISPOSED'">物品已处置，当前不提供领取指引。</p>
          <p v-else-if="custody.state === 'NOT_RECEIVED'">尚未确认接收，暂无领取地点与领取指引。</p>
          <p v-else>状态信息待核实，请以暂存点为准。</p>
        </template>
        <p v-else>暂存状态暂未提供，请稍后重试。</p>
      </div>

      <div class="links">
        <RouterLink class="plain" to="/guidance">查看归属证明指引 →</RouterLink>
        <RouterLink class="plain" to="/items">继续检索 →</RouterLink>
      </div>
      <p v-if="item.version !== undefined" class="meta">当前版本：{{ item.version }}（仅寻物帖发布者本人可见）</p>
    </div>
  </section>
</template>
