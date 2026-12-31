<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElPagination } from 'element-plus'
import 'element-plus/es/components/pagination/style/css'
import { useList } from './list'
import {
  CATEGORIES, buildSearchParams, formatDateTime, kindLabel, statusLabel, type PublicItem, type SearchForm,
} from './items'

const { items, page, size, total, load, error, busy } = useList<PublicItem>('public/items')
const form = reactive<SearchForm>({
  type: '', category: '', keyword: '', location: '', from: '', to: '', sort: 'updatedAt,desc',
})
const formError = ref('')

function search() {
  formError.value = ''
  if (form.from && form.to && form.from > form.to) {
    formError.value = '开始日期不能晚于结束日期'
    return
  }
  void load(1, buildSearchParams(form))
}

function reset() {
  formError.value = ''
  Object.assign(form, { type: '', category: '', keyword: '', location: '', from: '', to: '', sort: 'updatedAt,desc' })
  void load(1, {})
}

onMounted(() => void load(1))
</script>

<template>
  <section class="page">
    <span class="kicker">公开检索</span>
    <h1>找一找</h1>
    <div class="card">
      <form class="filters" @submit.prevent="search">
        <label>类型
          <select v-model="form.type" aria-label="信息类型">
            <option value="">全部</option>
            <option value="lost">寻物</option>
            <option value="found">招领</option>
          </select>
        </label>
        <label>类别
          <select v-model="form.category" aria-label="物品类别">
            <option value="">全部</option>
            <option v-for="category in CATEGORIES" :key="category" :value="category">{{ category }}</option>
          </select>
        </label>
        <label>关键词
          <input v-model="form.keyword" aria-label="关键词" maxlength="50" placeholder="公开描述关键词">
        </label>
        <label>地点
          <input v-model="form.location" aria-label="地点" placeholder="遗失或发现地点">
        </label>
        <label>开始日期
          <input v-model="form.from" type="date" aria-label="开始日期">
        </label>
        <label>结束日期
          <input v-model="form.to" type="date" aria-label="结束日期">
        </label>
        <label>排序
          <select v-model="form.sort" aria-label="排序">
            <option value="updatedAt,desc">最近更新</option>
            <option value="time,desc">发生时间</option>
          </select>
        </label>
        <button class="primary">检索</button>
        <button class="plain" type="button" @click="reset">清空</button>
      </form>
      <p v-if="formError" role="alert">{{ formError }}</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-else-if="!items.length">{{ busy ? '正在加载…' : '未找到匹配信息，请调整筛选条件。' }}</p>
      <div v-else class="item-list">
        <div v-for="item in items" :key="item.id" class="item-card">
          <div>
            <h3><RouterLink :to="`/items/${encodeURIComponent(item.id)}`">{{ item.summary }}</RouterLink></h3>
            <div class="meta">{{ kindLabel(item.type) }} · {{ item.category }} · {{ item.location || '地点未提供' }}</div>
            <small>发生时间：{{ formatDateTime(item.time) }}</small>
          </div>
          <div class="side">
            <span class="pill">{{ statusLabel(item.status) }}</span>
            <small>更新于 {{ formatDateTime(item.updatedAt) }}</small>
          </div>
        </div>
      </div>
      <p v-if="!error && total > 0" class="meta">共 {{ total }} 条公开信息</p>
      <ElPagination v-if="!error && total > size" :total="total" :page-size="size" :current-page="page"
        layout="prev, pager, next" @current-change="load($event)" />
    </div>
  </section>
</template>
