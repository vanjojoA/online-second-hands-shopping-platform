<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import AppHeader from '@/components/AppHeader.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getProductList } from '@/api/product'
import { getFavoriteIds } from '@/api/favorite'
import { userState } from '@/stores/user'

const route = useRoute()
const router = useRouter()

// 游客可浏览商品，只有登录后才有 userId
const loggedIn = computed(() => Boolean(userState.userId))

function goLogin() {
  router.push({ name: 'login', query: { redirect: route.fullPath } })
}

function goRegister() {
  router.push({ name: 'register', query: { redirect: route.fullPath } })
}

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

const filters = reactive({
  keyword: '',
  minPrice: null,
  maxPrice: null
})

const hasFilter = computed(
  () =>
    Boolean(filters.keyword.trim()) ||
    typeof filters.minPrice === 'number' ||
    typeof filters.maxPrice === 'number'
)

function buildParams() {
  const params = { page: page.value, size: size.value }

  const keyword = filters.keyword.trim()
  if (keyword) params.keyword = keyword
  if (typeof filters.minPrice === 'number') params.minPrice = filters.minPrice
  if (typeof filters.maxPrice === 'number') params.maxPrice = filters.maxPrice

  return params
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getProductList(buildParams())
    const data = res.data || {}
    products.value = Array.isArray(data.records) ? data.records : []
    total.value = Number(data.total || 0)
  } catch {
    // 错误提示由 axios 拦截器统一处理，这里保持列表可用
  } finally {
    loading.value = false
  }
}

function searchFor(keyword) {
  filters.keyword = keyword
  handleSearch()
}

const popularSearches = ['教材', '数码', '宿舍好物', '运动装备']

function handleSearch() {
  const { minPrice, maxPrice } = filters
  if (typeof minPrice === 'number' && typeof maxPrice === 'number' && minPrice > maxPrice) {
    ElMessage.warning('最低价不能大于最高价')
    return
  }
  page.value = 1
  fetchList()
}

function resetFilters() {
  filters.keyword = ''
  filters.minPrice = null
  filters.maxPrice = null
  page.value = 1
  fetchList()
}

function handleSizeChange(val) {
  size.value = val
  page.value = 1
  fetchList()
}

function handlePageChange(val) {
  page.value = val
  fetchList()
}

onMounted(() => {
  fetchList()
  loadFavoriteIds()
})
</script>

<template>
  <div class="product-page">
    <AppHeader />

    <main class="content">
      <section class="hero">
        <div class="hero-copy">
          <span class="eyebrow"><i></i> CAMPUS REUSE MARKET</span>
          <h1>好物循环，<br /><span>让生活更有灵感</span></h1>
          <p>让闲置找到新主人，也让喜欢的好物刚好来到你身边。</p>
          <div class="hero-note"><span class="note-mark">↗</span> 逛逛同学们正在转让的好东西</div>
        </div>
        <div class="hero-art" aria-hidden="true">
          <div class="art-orbit orbit-one"></div>
          <div class="art-orbit orbit-two"></div>
          <div class="art-sun"></div>
          <div class="art-card art-card-back"><span>GOOD<br />THINGS</span><b>↗</b></div>
          <div class="art-card art-card-front">
            <span class="art-card-icon">✳</span>
            <span class="art-card-caption">SECOND LIFE</span>
            <strong>闲置好物<br />再遇知音</strong>
            <span class="art-card-line"></span>
          </div>
          <span class="art-spark spark-one">✳</span>
          <span class="art-spark spark-two">✦</span>
        </div>
      </section>

      <section class="search-panel" aria-label="商品搜索">
        <div class="search-heading">
          <div>
            <span class="search-kicker">FIND YOUR NEXT FAVORITE</span>
            <h2>想找点什么？</h2>
          </div>
          <span class="search-aside">按关键词和价格，发现校园好物</span>
        </div>

        <div class="search-bar">
          <el-input
            v-model="filters.keyword"
            :prefix-icon="Search"
            size="large"
            clearable
            placeholder="搜索商品名称，例如：C++ 教材"
            class="keyword-input"
            @keyup.enter="handleSearch"
          />
          <div class="price-range">
            <el-input-number
              v-model="filters.minPrice"
              :min="0"
              :controls="false"
              size="large"
              placeholder="最低价"
              class="price-input"
              aria-label="最低价"
              @keyup.enter="handleSearch"
            />
            <span class="dash">—</span>
            <el-input-number
              v-model="filters.maxPrice"
              :min="0"
              :controls="false"
              size="large"
              placeholder="最高价"
              class="price-input"
              aria-label="最高价"
              @keyup.enter="handleSearch"
            />
          </div>
          <el-button type="primary" size="large" :icon="Search" class="search-submit" @click="handleSearch">
            搜索好物
          </el-button>
          <el-button size="large" :icon="Refresh" class="reset-button" aria-label="重置筛选" @click="resetFilters">
            重置
          </el-button>
        </div>

        <div class="popular-searches">
          <span class="popular-label">热门搜索</span>
          <button v-for="term in popularSearches" :key="term" type="button" @click="searchFor(term)">
            {{ term }}
          </button>
        </div>
      </section>

      <div v-if="!loggedIn" class="guest-bar">
        <div class="guest-copy">
          <span class="guest-icon">✦</span>
          <span><strong>加入校园集市</strong><small>联系卖家、发布闲置，让好物继续流转</small></span>
        </div>
        <div class="guest-bar-actions">
          <el-button round @click="goLogin">登录</el-button>
          <el-button round type="primary" @click="goRegister">免费注册 <span class="button-arrow">↗</span></el-button>
        </div>
      </div>

      <section class="listing-section">
        <div class="result-bar">
          <div class="result-heading">
            <span class="section-kicker">FRESH FINDS</span>
            <div class="result-title-row">
              <h2 class="result-title">{{ hasFilter ? '筛选结果' : '刚刚上架' }}</h2>
              <span class="result-count">{{ total }} 件好物</span>
            </div>
          </div>
          <span class="result-hint"><i></i> 仅展示在售商品</span>
        </div>

        <section v-loading="loading" class="list-area">
          <el-empty
            v-if="!loading && products.length === 0"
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
            layout="total, sizes, prev, pager, next, jumper"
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
.product-page {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(ellipse at 50% 0%, rgba(221, 236, 227, 0.5), transparent 40%),
    var(--sp-bg);
}

.content {
  width: min(100%, 1280px);
  margin: 0 auto;
  padding: 30px 32px 68px;
  flex: 1;
}

.hero {
  position: relative;
  min-height: 300px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 42px 64px;
  border-radius: 28px;
  color: #fff;
  background: linear-gradient(112deg, #164e3b 0%, #1d684e 54%, #338567 100%);
  box-shadow: 0 20px 48px rgba(25, 88, 64, 0.18);
}

.hero::before {
  content: '';
  position: absolute;
  width: 450px;
  height: 450px;
  top: -285px;
  left: 29%;
  border: 1px solid rgba(255, 255, 255, 0.09);
  border-radius: 50%;
}

.hero-copy { position: relative; z-index: 2; max-width: 590px; }
.eyebrow, .search-kicker, .section-kicker {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 1.8px;
}
.eyebrow { color: rgba(255, 255, 255, 0.74); }
.eyebrow i, .result-hint i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #b5e5bd;
  box-shadow: 0 0 0 4px rgba(181, 229, 189, 0.13);
}
.hero h1 {
  margin-top: 19px;
  font-size: clamp(34px, 4vw, 48px);
  line-height: 1.28;
  font-weight: 750;
  letter-spacing: -1.2px;
}
.hero h1 span { color: #d1efbf; }
.hero-copy > p { margin-top: 13px; color: rgba(255,255,255,.76); font-size: 14px; }
.hero-note { display: inline-flex; align-items: center; gap: 9px; margin-top: 24px; color: rgba(255,255,255,.88); font-size: 12px; }
.note-mark { display: grid; place-items: center; width: 21px; height: 21px; border: 1px solid rgba(255,255,255,.45); border-radius: 50%; }

.hero-art { position: relative; z-index: 1; width: 340px; height: 244px; flex: 0 0 340px; margin-right: 25px; }
.art-orbit { position: absolute; border: 1px solid rgba(224, 244, 220, .22); border-radius: 50%; }
.orbit-one { width: 265px; height: 265px; top: -12px; left: 42px; }
.orbit-two { width: 210px; height: 210px; top: 16px; left: 69px; border-style: dashed; border-color: rgba(224,244,220,.19); }
.art-sun { position: absolute; width: 132px; height: 132px; top: 47px; left: 112px; border-radius: 50%; background: #b6d996; box-shadow: 0 0 75px rgba(195, 230, 162, .22); }
.art-card { position: absolute; width: 150px; height: 190px; border-radius: 15px; box-shadow: 0 18px 40px rgba(10, 44, 30, .22); }
.art-card-back { top: 38px; left: 46px; display: flex; align-items: flex-start; justify-content: space-between; padding: 16px; color: #315c3c; background: #e9ecc9; transform: rotate(-12deg); }
.art-card-back span { font-size: 10px; line-height: 1.4; letter-spacing: 1.6px; font-weight: 800; }
.art-card-back b { font-size: 18px; }
.art-card-front { top: 38px; left: 143px; display: flex; flex-direction: column; align-items: flex-start; padding: 16px; color: #1e513b; background: #fffdf4; transform: rotate(8deg); }
.art-card-icon { font-size: 22px; color: #e29059; line-height: 1; }
.art-card-caption { margin-top: 12px; color: #7a927e; font-size: 8px; letter-spacing: 1.5px; }
.art-card-front strong { margin-top: 8px; font-size: 20px; line-height: 1.45; letter-spacing: .4px; }
.art-card-line { width: 40px; height: 3px; margin-top: 12px; border-radius: 3px; background: #e49a64; }
.art-spark { position: absolute; color: #e3edc3; }
.spark-one { top: 18px; left: 254px; font-size: 22px; }
.spark-two { bottom: 24px; left: 67px; font-size: 16px; }

.search-panel {
  position: relative;
  z-index: 3;
  margin: -27px 28px 0;
  padding: 24px 28px 18px;
  border: 1px solid rgba(227, 234, 228, .85);
  border-radius: 20px;
  background: #fff;
  box-shadow: 0 14px 38px rgba(31, 54, 41, .08);
}
.search-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; margin-bottom: 15px; }
.search-kicker, .section-kicker { color: #8b9d91; font-size: 9px; letter-spacing: 1.55px; }
.search-heading h2 { margin-top: 4px; color: var(--sp-text); font-size: 19px; letter-spacing: -.3px; }
.search-aside { padding-bottom: 3px; color: #98a39b; font-size: 12px; }
.search-bar { display: flex; align-items: center; gap: 10px; }
.keyword-input { flex: 1 1 300px; min-width: 150px; }
.price-range { display: flex; align-items: center; gap: 8px; }
.price-input { width: 112px; }
.dash { color: #a7b0a9; }
.search-submit { min-width: 126px; }
.search-bar :deep(.el-input__wrapper), .search-bar :deep(.el-input-number .el-input__wrapper) {
  min-height: 42px;
  border-radius: 10px;
  box-shadow: 0 0 0 1px #e8ede9 inset;
}
.search-bar :deep(.el-input__wrapper:hover), .search-bar :deep(.el-input-number .el-input__wrapper:hover) { box-shadow: 0 0 0 1px #b4d2c1 inset; }
.search-bar :deep(.el-input__wrapper.is-focus), .search-bar :deep(.el-input-number .el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px var(--sp-primary) inset; }
.search-bar :deep(.el-input-number .el-input__inner) { text-align: left; }
.reset-button { padding-inline: 12px; color: #738078; }
.popular-searches { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
.popular-label { margin-right: 2px; color: #8a978e; font-size: 11px; }
.popular-searches button { padding: 5px 11px; border: 1px solid #edf1ed; border-radius: 999px; color: #59675e; background: #f8faf8; font: inherit; font-size: 11px; cursor: pointer; transition: .18s ease; }
.popular-searches button:hover { border-color: #bcd6c6; color: var(--sp-primary); background: #f1f8f2; }

.guest-bar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin: 24px 28px 0; padding: 15px 20px; border: 1px solid #e0eadf; border-radius: 15px; background: linear-gradient(100deg,#f1f7ee,#f7faf4); }
.guest-copy { display: flex; align-items: center; gap: 12px; color: #56675a; font-size: 13px; }
.guest-copy strong, .guest-copy small { display: block; }
.guest-copy strong { color: #344b39; font-size: 13px; }
.guest-copy small { margin-top: 3px; color: #849187; font-size: 11px; }
.guest-icon { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 11px; color: #39805c; background: #e2efdf; font-size: 17px; }
.guest-bar-actions { display: flex; gap: 8px; }
.button-arrow { margin-left: 4px; }

.listing-section { margin: 42px 28px 0; }
.result-bar { display: flex; align-items: flex-end; justify-content: space-between; gap: 14px; margin-bottom: 17px; }
.result-heading { display: flex; flex-direction: column; gap: 5px; }
.result-title-row { display: flex; align-items: center; gap: 10px; }
.result-title { color: #26352c; font-size: 23px; font-weight: 720; letter-spacing: -.5px; }
.result-count { padding: 4px 9px; border: 1px solid #e6ece6; border-radius: 999px; color: #7d8b80; background: #fff; font-size: 10px; }
.result-hint { display: inline-flex; align-items: center; gap: 8px; padding-bottom: 3px; color: #8a968d; font-size: 11px; }
.result-hint i { width: 6px; height: 6px; background: #5ca676; box-shadow: 0 0 0 4px rgba(92,166,118,.1); }
.list-area { min-height: 230px; }
.product-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 20px; }
.pagination { display: flex; justify-content: center; margin-top: 30px; }
.pagination :deep(.el-pagination) { flex-wrap: wrap; justify-content: center; row-gap: 10px; }
.app-footer { display: flex; align-items: center; justify-content: center; gap: 9px; padding: 22px 24px 30px; color: #98a39b; font-size: 11px; }
.footer-mark { display: grid; place-items: center; width: 20px; height: 20px; border-radius: 6px; color: #fff; background: #548366; font-size: 11px; font-weight: 700; }

@media (max-width: 1050px) {
  .content { padding-inline: 24px; }
  .hero { padding-inline: 44px; }
  .hero-art { margin-right: -4px; transform: scale(.9); transform-origin: center right; }
  .product-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .search-panel, .guest-bar, .listing-section { margin-left: 12px; margin-right: 12px; }
}

@media (max-width: 760px) {
  .content { padding: 20px 18px 48px; }
  .hero { min-height: 250px; padding: 32px 30px; border-radius: 22px; }
  .hero h1 { font-size: 36px; }
  .hero-art { position: absolute; right: -78px; opacity: .38; transform: scale(.82); }
  .hero-copy { max-width: 520px; }
  .search-panel { margin: -18px 4px 0; padding: 20px; }
  .search-bar { flex-wrap: wrap; }
  .keyword-input { flex: 1 1 100%; }
  .price-range { flex: 1 1 auto; }
  .price-input { flex: 1; width: auto; min-width: 0; }
  .search-submit { flex: 1 1 40%; }
  .reset-button { flex: 1 1 25%; }
  .guest-bar, .listing-section { margin-left: 4px; margin-right: 4px; }
  .guest-bar { align-items: flex-start; }
  .product-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
  .listing-section { margin-top: 34px; }
}

@media (max-width: 480px) {
  .content { padding: 14px 13px 38px; }
  .hero { min-height: 238px; padding: 27px 22px; border-radius: 19px; }
  .hero h1 { font-size: 31px; }
  .hero-copy > p { max-width: 255px; font-size: 12px; line-height: 1.7; }
  .hero-art { right: -151px; opacity: .25; }
  .search-panel { padding: 17px 15px 14px; border-radius: 16px; }
  .search-heading h2 { font-size: 17px; }
  .search-aside { max-width: 104px; text-align: right; font-size: 10px; line-height: 1.5; }
  .price-range { width: 100%; }
  .search-submit { flex-basis: 58%; }
  .guest-bar { padding: 13px; }
  .guest-copy small { max-width: 180px; line-height: 1.5; }
  .guest-bar-actions { align-self: center; }
  .guest-bar-actions :deep(.el-button) { padding-inline: 11px; }
  .guest-bar-actions :deep(.el-button:first-child) { display: none; }
  .listing-section { margin-top: 31px; }
  .result-title { font-size: 20px; }
  .result-hint { font-size: 10px; }
  .product-grid { gap: 10px; }
  .pagination { overflow: hidden; }
  .app-footer { padding: 18px 12px 24px; font-size: 10px; }
}

@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after { scroll-behavior: auto !important; transition-duration: .01ms !important; animation-duration: .01ms !important; }
}
</style>
