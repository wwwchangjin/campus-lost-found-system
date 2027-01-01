<script setup lang="ts">
import { ref, onUnmounted } from 'vue'
import { apiPath, request } from './api'

const { found = false } = defineProps<{ found?:boolean }>()
const features = ref('')
type Created = { id:string; status:string; publicPreview:null | { category:string; location:string; summary:string } }
const categories = ['生活用品', '证件', '电子产品', '随身', '学习', '其他']
const category = ref('')
const time = ref('')
const location = ref('')
const description = ref('')
const photos = ref<{ file:File; url:string; id?:string }[]>([])
const photoPicker = ref<HTMLInputElement>()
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

function removePhotos() {
  release()
  if (photoPicker.value) photoPicker.value.value = ''
  confirmed.value = false
  error.value = ''
}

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
  if (!location.value.trim()) { error.value = found ? '发现地点必填' : '遗失地点必填'; return }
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
    result.value = found ? await request<Created>('found-posts', 'POST', {
      category: category.value, foundAt: new Date(time.value).toISOString(), foundLocation: location.value.trim(),
      publicDescription: description.value.trim(), privateFeatures: features.value.trim(), images,
    }) : await request<Created>('lost-posts', 'POST', {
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
    <h1>{{ found ? (result ? '拾物登记成功' : '登记拾物信息') : (result ? '寻物信息已发布' : '发布寻物信息') }}</h1>
    <div v-if="result" class="card" role="status">
      <span class="pill">{{ found ? (result.status === 'PUBLISHED' ? '已公开' : '已登记，暂未公开') : '寻找中' }}</span>
      <template v-if="found">
        <p v-if="result.status === 'PUBLISHED'">访客可以检索这条信息。独有特征不会公开。</p>
        <p v-else>{{ photos.length ? '带图信息仅作登记，文字和图片均不对访客展示。' : '当前未开启自动公开，访客无法检索这条信息。' }}</p>
        <p>登记不代表实物已入库。</p>
      </template>
      <template v-if="result.publicPreview">
        <p>{{ result.publicPreview.category }} · {{ result.publicPreview.location }}</p>
        <p class="preview">{{ result.publicPreview.summary }}</p>
      </template>
      <div v-if="result.publicPreview" class="photos">
        <img v-for="photo in photos" :key="photo.url" :src="apiPath('files/' + photo.id + '/content')" alt="已发布的物品配图" />
      </div>
      <p>信息编号 {{ result.id }}</p>
      <RouterLink v-if="!found" to="/posts/mine">管理我的寻物信息 →</RouterLink>
      <RouterLink v-else to="/">返回账户</RouterLink>
    </div>
    <form v-else class="card" @submit.prevent="publish">
      <fieldset :disabled="busy" style="padding:0;border:0;min-width:0">
        <div class="pair">
          <label>物品类别<select required v-model="category"><option disabled value="">选择类别</option>
            <option v-for="c in categories" :key="c">{{ c }}</option></select></label>
          <label>{{ found ? '发现时间' : '遗失时间' }}<input required type="datetime-local" v-model="time" /></label>
        </div>
        <label>{{ found ? '发现地点' : '遗失地点' }}<input v-model="location" maxlength="120" placeholder="例如，图书馆二楼自习区" /></label>
        <label>公开描述<textarea required v-model="description" rows="4" maxlength="1000" placeholder="请描述物品的颜色和一般外观"></textarea></label>
        <small>联系方式默认隐藏。请勿填写完整学号、证件号、联系方式或密码。</small>
        <template v-if="found">
          <label>独有特征（选填，不公开）<textarea v-model="features" rows="2" maxlength="1000" placeholder="例如内侧的特殊标记，供归属核验"></textarea></label>
          <small>请勿在地点或公开描述中透露独有特征。此栏也请勿填写证件号、完整学号、联系方式或口令。</small>
          <small>启用自动公开时，仅通过检查的纯文字信息会进入公开检索。</small>
        </template>
        <label>物品配图（选填）<input ref="photoPicker" type="file" accept="image/jpeg,image/png" multiple @change="selectPhotos" /></label>
        <small>每张限 10 MB，支持 JPEG、PNG。上传前请隐去证件信息与独有标记。</small>
        <div v-if="photos.length" class="photos"><img v-for="photo in photos" :key="photo.url" :src="photo.url" alt="待上传图片预览" /></div>
        <div v-if="found && photos.length" class="photo-policy">
          <p>保留图片将只登记，不公开整条信息。如希望公开，请在提交前移除图片。</p>
          <button type="button" class="plain" @click="removePhotos">移除全部图片，改为纯文字</button>
        </div>
        <label v-if="photos.length" class="confirm"><input v-model="confirmed" type="checkbox" required />已核对图片，没有敏感信息或独有标记</label>
        <p v-if="error" role="alert">{{ error }}</p>
        <button type="submit" class="primary">{{ busy ? '提交中…' : (found ? (photos.length ? '仅登记，暂不公开' : '提交拾物登记') : '发布寻物信息') }}</button>
      </fieldset>
    </form>
  </section>
</template>
