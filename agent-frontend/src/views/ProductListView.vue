<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { categories, conditions } from '@/utils/catalog'
import { Search } from '@element-plus/icons-vue'
import AppHeader from '@/components/AppHeader.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getProductList } from '@/api/product'
import { getFavoriteIds } from '@/api/favorite'
import { userState } from '@/stores/user'

const route = useRoute()
const router = useRouter()

// 游客可浏览商品，只有登录后才有 userId
const loggedIn = computed(() => Boolean(userState.userId))

async function loadFavoriteIds() {
  if (!loggedIn.value) {
    favoriteIds.value = new Set()
    return
  }
  try {
    // 静默请求：后端还没部署收藏接口时，不要每次进列表都弹错误
    const res = await getFavoriteIds({ __silent: true })
    favoriteIds.value = new Set((res.data || []).map((id) => Number(id)))
  } catch {
    // 忽略
  }
}

function onFavoriteChanged({ id, favorited }) {
  const next = new Set(favoriteIds.value)
  if (favorited) next.add(Number(id))
  else next.delete(Number(id))
  favoriteIds.value = next
}
const products = ref([])
const total = ref(0)
const loading = ref(false)
const page = ref(1)
const size = ref(8)
const favoriteIds = ref(new Set())

const defaults = { keyword: '', minPrice: null, maxPrice: null, categoryId: null,
  conditionLevel: null, tradeLocation: '', sort: 'latest' }
const filters = reactive({ ...defaults })
const failed = ref(false)
const applied = ref({})
const chips = computed(() => {
  const f = applied.value
  return Object.entries({
    keyword: f.keyword, categoryId: categories[f.categoryId], conditionLevel: conditions[f.conditionLevel],
    tradeLocation: f.tradeLocation, minPrice: f.minPrice != null ? `最低 ¥${f.minPrice}` : '',
    maxPrice: f.maxPrice != null ? `最高 ¥${f.maxPrice}` : ''
  }).filter(([, value]) => value)
})
const hasFilter = computed(() => chips.value.length > 0)
let sequence = 0
async function fetchList() {
  const request = ++sequence
  loading.value = true
  failed.value = false
  try {
    const res = await getProductList({ ...applied.value, page: page.value, size: size.value })
    if (request !== sequence) return
    products.value = res.data?.records || []
    total.value = Number(res.data?.total || 0)
  } catch {
    if (request !== sequence) return
    failed.value = true
    products.value = []
    total.value = 0
  } finally {
    if (request === sequence) loading.value = false
  }
}

function readQuery(q) {
  const text = key => typeof q[key] === 'string' ? q[key].trim() : ''
  const price = key => text(key) && Number.isFinite(+q[key]) && +q[key] >= 0 ? +q[key] : null
  const category = Number(q.categoryId)
  const level = Number(q.conditionLevel)
  Object.assign(filters, {
    keyword: text('keyword').slice(0,100), tradeLocation: text('tradeLocation').slice(0,40),
    categoryId: categories[category] ? category : null,
    conditionLevel: conditions[level] ? level : null,
    sort: ['priceAsc','priceDesc'].includes(q.sort) ? q.sort : 'latest',
    minPrice: price('minPrice'), maxPrice: price('maxPrice')
  })
  page.value = Number.isSafeInteger(+q.page) && +q.page > 0 && +q.page <= 2147483647 ? +q.page : 1
  size.value = [8,12,20,40].includes(+q.size) ? +q.size : 8
  applied.value = { ...filters }
  fetchList()
}
function navigate(values, nextPage = 1, nextSize = size.value) {
  const query = {}
  for (const [key, value] of Object.entries(values)) {
    if (value != null && value !== defaults[key]) query[key] = String(value).trim()
  }
  if (nextPage > 1) query.page = String(nextPage)
  if (nextSize !== 8) query.size = String(nextSize)
  const target = { name: 'products', query }
  if (router.resolve(target).fullPath === route.fullPath) readQuery(query)
  else router.push(target)
}
function handleSearch() {
  if (filters.minPrice != null && filters.maxPrice != null && filters.minPrice > filters.maxPrice) {
    return ElMessage.warning('最低价不能大于最高价')
  }
  navigate(filters)
}
function resetFilters() { navigate(defaults) }
function handleSizeChange(val) { navigate(applied.value, 1, val) }
function handlePageChange(val) { navigate(applied.value, val) }
watch(() => route.query, q => { if (route.name === 'products') readQuery(q) }, { immediate: true })
onMounted(loadFavoriteIds)
</script>

<template>
  <div class="product-page">
    <AppHeader />

    <main class="content">
      <section class="hero">
        <h1>校园好物集市</h1>
        <el-input v-model="filters.keyword" :prefix-icon="Search" maxlength="100" clearable
          placeholder="搜教材、耳机、自行车…" size="large" @keyup.enter="handleSearch" @clear="handleSearch">
          <template #append><el-button @click="handleSearch">搜索</el-button></template>
        </el-input>
      </section>
      <section class="panel" aria-label="筛选商品">
        <div class="categories">
          <button v-for="(name,i) in categories" :key="i" :aria-pressed="filters.categoryId === (i || null)"
            @click="filters.categoryId = i || null; handleSearch()">{{ name || '全部分类' }}</button>
        </div>
        <div class="options">
          <el-select v-model="filters.conditionLevel" placeholder="全部成色" clearable @change="handleSearch">
            <el-option v-for="(name,i) in conditions.slice(1)" :key="name" :value="i+1" :label="name" />
          </el-select>
          <el-input v-model="filters.tradeLocation" maxlength="40" @keyup.enter="handleSearch" placeholder="面交地点" clearable @clear="handleSearch" />
          <div class="range" @keyup.enter="handleSearch">
            <el-input-number v-model="filters.minPrice" placeholder="最低价" :min="0" :controls="false" :precision="2" />
            至
            <el-input-number v-model="filters.maxPrice" placeholder="最高价" :min="0" :controls="false" :precision="2" />
          </div>
          <el-button type="primary" @click="handleSearch">应用筛选</el-button>
          <el-button text @click="resetFilters">重置</el-button>
        </div>
        <div class="chips">
          <button v-for="limit in [20,50,100]" :key="limit"
            @click="filters.minPrice=null; filters.maxPrice=limit; handleSearch()">{{ limit }} 元以内</button>
          <el-tag v-for="[key,label] in chips" :key="key" closable
            @close="navigate({ ...applied, [key]: defaults[key] })">{{ label }}</el-tag>
        </div>
      </section>
      <section class="listing-section">
        <div class="result-bar">
          <h2>{{ hasFilter ? '筛选结果' : '在售好物' }} <small v-if="!failed && !loading">{{ total }} 件</small></h2>
          <el-select v-model="filters.sort" aria-label="排序方式" @change="handleSearch">
            <el-option label="最新发布" value="latest" />
            <el-option label="价格从低到高" value="priceAsc" />
            <el-option label="价格从高到低" value="priceDesc" />
          </el-select>
        </div>
        <section v-loading="loading" class="list-area">
          <el-empty v-if="failed" description="商品加载失败，请检查网络或服务状态">
            <el-button @click="fetchList">重新加载</el-button>
          </el-empty>
          <el-empty
            v-else-if="!loading && products.length === 0"
            description="暂时没有符合条件的商品，换个关键词试试吧"
          >
            <el-button type="primary" plain @click="resetFilters">查看全部商品</el-button>
          </el-empty>

          <div v-else class="product-grid">
            <ProductCard
              v-for="item in products"
              :key="item.id"
              :product="item"
              :favorited="favoriteIds.has(Number(item.id))"
              :can-favorite="true"
              @favorite-changed="onFavoriteChanged"
            />
          </div>
        </section>

        <div v-if="total > 0" class="pagination">
          <el-pagination
            background
            layout="prev, pager, next, sizes" :pager-count="5"
            :total="total"
            :current-page="page"
            :page-size="size"
            :page-sizes="[8, 12, 20, 40]"
            @size-change="handleSizeChange"
            @current-change="handlePageChange"
          />
        </div>
      </section>
    </main>

    <footer class="app-footer">
      <span class="footer-mark">集</span>
      <span>让闲置流转，让校园生活更美好</span>
    </footer>
  </div>
</template>

<style scoped>
.content { width:min(1216px,94%); margin:24px auto; }
.hero, .result-bar, .range, .categories, .chips, .app-footer { display:flex; align-items:center; gap:10px; }
.hero, .result-bar { justify-content:space-between; }
.hero { padding:27px 32px; background:linear-gradient(110deg,#154a37,#287755); color:white; border-radius:18px 18px 0 0; }
.hero h1 { font-size:26px; letter-spacing:2px; }
.hero .el-input { width:min(56%,620px); --el-border-radius-base:10px; }
.hero :deep(.el-input-group__append) { background:#def4a8; color:#164e38; font-weight:bold; box-shadow:none; }
.panel { background:white; padding:20px 26px; border:1px solid var(--sp-border); border-radius:0 0 18px 18px; }
.categories,.chips { flex-wrap:wrap; }
button:not(.el-button) { cursor:pointer; border:none; background:transparent; color:#45554b; font:inherit; padding:8px 12px; border-radius:9px; }
.categories { font-size:15px; }
.categories button:hover,.categories button[aria-pressed=true] { color:#fff; background:var(--sp-primary); }
.options { display:grid; grid-template-columns:1fr 1.3fr 2fr auto auto; gap:12px; margin:16px 0 12px; padding-top:16px; border-top:1px solid var(--sp-border); }
.options > *, .range > * { min-width:0; margin:0; }
.range { color:#778579; font-size:13px; }
.range .el-input-number { width:100%; }
.chips { font-size:13px; }
.chips button { background:#f3f6f3; padding:5px 10px; }
.chips button:hover { color:var(--sp-primary); text-decoration:underline; }
.chips :deep(.el-tag__content) { max-width:45vw; overflow:hidden; text-overflow:ellipsis; }
.result-bar { margin:24px 0 16px; }
.result-bar h2 { font-size:21px; }
.result-bar small { font-size:14px; color:#627368; font-weight:400; }
.result-bar .el-select { width:145px; }
.list-area { min-height:250px; }
.product-grid { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap:18px; }
.pagination { margin:24px auto; }
.pagination :deep(.el-pagination) { flex-wrap:wrap; justify-content:center; gap:8px; }
.app-footer { justify-content:center; color:#647369; padding:24px; font-size:13px; }
.footer-mark { color:white; background:#276348; padding:3px 6px; border-radius:6px; }
@media(max-width:960px) {
  .product-grid { grid-template-columns:repeat(3,minmax(0,1fr)); }
  .options { grid-template-columns:repeat(2,minmax(0,1fr)) auto auto; }
  .range { grid-column:1 / 3; }
  .options > :first-child { grid-column:span 2; }
  .options > :nth-child(2) { grid-column:span 2; }
}
@media(max-width:680px) {
  .content { margin:12px auto; }
  .hero { padding:16px; flex-direction:column; align-items:start; }
  .hero h1 { font-size:20px; }
  .hero .el-input { width:100%; }
  .panel { padding:12px; }
  .categories { display:grid; grid-template-columns:repeat(3,1fr); font-size:14px; gap:4px; }
  .categories button { padding:7px 0; }
  .options { grid-template-columns:repeat(4,minmax(0,1fr)); gap:8px; }
  .range { grid-column:1/-1; }
  .options .el-button { grid-column:span 2; }
  .product-grid { grid-template-columns:repeat(2,minmax(0,1fr)); gap:10px; }
  .result-bar h2 { font-size:17px; }
  .chips { gap:5px; }
}
</style>
