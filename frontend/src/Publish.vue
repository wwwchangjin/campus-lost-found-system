<script setup lang="ts">
import { ref, onUnmounted } from 'vue'
import { apiPath, request } from './api'

type Created = { id:string; status:string; publicPreview:{ category:string; location:string; summary:string } }
const categories = ['生活用品', '证件', '电子产品', '随身', '学习', '其他']
const category = ref('')
const time = ref('')
const location = ref('')
const description = ref('')
const photos = ref<{ file:File; url:string; id?:string }[]>([])
const confirmed = ref(false)
const busy = ref(false)
const error = ref('')
const result = ref<Created>()

function release() {
  for (const photo of photos.value) {
    URL.revokeObjectURL(photo.url)
    if (photo.id && !result.value) void request('files/' + photo.id, 'DELETE').catch(() => {})
  }
  photos.value = []
}
onUnmounted(release)

function selectPhotos(event:Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  release()
  error.value = ''
  confirmed.value = false
  if (files.some(f => !['image/png','image/jpeg'].includes(f.type) || f.size > 10485760)) {
    input.value = ''
    error.value = '请选择不超过 10 MB 的 PNG 或 JPEG 图片'
    return
  }
  photos.value = files.map(file => ({ file, url:URL.createObjectURL(file) }))
}

async function publish() {
  if (busy.value || result.value) return
  if (!location.value.trim()) { error.value = '遗失地点必填'; return }
  if (Date.parse(time.value) > Date.now()) { error.value = '时间不能晚于现在'; return }
  busy.value = true
  error.value = ''
  try {
    const images:string[] = []
    for (const photo of photos.value) {
      if (!photo.id) {
        const body = new FormData()
        body.append('file', photo.file)
        body.append('purpose', 'PUBLIC_IMAGE')
        photo.id = (await request<{fileId:string}>('files', 'POST', body)).fileId
      }
      images.push(photo.id)
    }
    result.value = await request<Created>('lost-posts', 'POST', {
      category: category.value, lostAt: new Date(time.value).toISOString(), lostLocation: location.value.trim(),
      description: description.value.trim(), contactVisibility: 'NONE', images,
    })
  } catch (e) {
    error.value = e instanceof Error ? e.message : '提交失败，请稍后重试'
  } finally { busy.value = false }
}
</script>

<template>
  <section class="page post-page">
    <span class="kicker">校园失物招领</span>
    <h1>{{ result ? '寻物信息已发布' : '发布寻物信息' }}</h1>
    <div v-if="result" class="card" role="status">
      <span class="pill">寻找中</span>
      <p>{{ result.publicPreview.category }} · {{ result.publicPreview.location }}</p>
      <p class="preview">{{ result.publicPreview.summary }}</p>
      <div class="photos">
        <img v-for="photo in photos" :key="photo.url" :src="apiPath('files/' + photo.id + '/content')" alt="已发布的物品配图" />
      </div>
      <p>信息编号 {{ result.id }}</p>
      <RouterLink to="/">返回账户</RouterLink>
    </div>
    <form v-else class="card" @submit.prevent="publish">
      <fieldset :disabled="busy" style="padding:0;border:0;min-width:0">
        <div class="pair">
          <label>物品类别<select required v-model="category"><option disabled value="">选择类别</option>
            <option v-for="c in categories" :key="c">{{ c }}</option></select></label>
          <label>遗失时间<input required type="datetime-local" v-model="time" /></label>
        </div>
        <label>遗失地点<input v-model="location" maxlength="120" placeholder="例如，图书馆二楼自习区" /></label>
        <label>公开描述<textarea required v-model="description" rows="4" maxlength="1000" placeholder="请描述物品的颜色、外观和遗失经过"></textarea></label>
        <small>联系方式默认隐藏。请勿填写完整学号、证件号、联系方式或密码。</small>
        <label>物品配图（选填）<input type="file" accept="image/jpeg,image/png" multiple @change="selectPhotos" /></label>
        <small>每张限 10 MB，支持 JPEG、PNG。上传前请隐去证件信息与独有标记。</small>
        <div v-if="photos.length" class="photos"><img v-for="photo in photos" :key="photo.url" :src="photo.url" alt="待上传图片预览" /></div>
        <label v-if="photos.length" class="confirm"><input v-model="confirmed" type="checkbox" required />已核对图片，没有敏感信息或独有标记</label>
        <p v-if="error" role="alert">{{ error }}</p>
        <button type="submit" class="primary">{{ busy ? '提交中…' : '发布寻物信息' }}</button>
      </fieldset>
    </form>
  </section>
</template>
