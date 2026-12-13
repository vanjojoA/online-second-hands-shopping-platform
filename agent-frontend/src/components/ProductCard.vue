<script setup>
import ProductFacts from '@/components/ProductFacts.vue'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Picture, Star, StarFilled } from '@element-plus/icons-vue'
import { toggleFavorite } from '@/api/favorite'
import { getToken } from '@/utils/auth'
import { resolveImageUrl } from '@/utils/url'

const props = defineProps({
  product: {
    type: Object,
    required: true
  },
  favorited: {
    type: Boolean,
    default: false
  },
  canFavorite: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['favorite-changed'])

const router = useRouter()
const localFavorited = ref(props.favorited)
const toggling = ref(false)

watch(
  () => props.favorited,
  (value) => {
    localFavorited.value = value
  }
)

async function onToggleFavorite() {
  if (!getToken()) {
    ElMessage.warning('登录后才能收藏商品')
    router.push({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } })
    return
  }
  if (toggling.value) return

  toggling.value = true
  try {
    const res = await toggleFavorite(props.product.id)
    localFavorited.value = Boolean(res.data?.favorited)
    emit('favorite-changed', { id: props.product.id, favorited: localFavorited.value })
    ElMessage.success(localFavorited.value ? '已收藏' : '已取消收藏')
  } catch {
    // 错误提示由拦截器处理
  } finally {
    toggling.value = false
  }
}

const image = computed(() => resolveImageUrl(props.product.imageUrls))

const statusMeta = computed(() => {
  switch (props.product.status) {
    case 1:
      return { text: '在售', type: 'success' }
    case 2:
      return { text: '已售出', type: 'info' }
    default:
      return { text: '待审核', type: 'warning' }
  }
})

const priceText = computed(() => {
  const value = Number(props.product.price)
  return Number.isFinite(value) ? value.toFixed(2) : '0.00'
})

const timeText = computed(() => {
  const time = props.product.createTime
  return time ? String(time).replace('T', ' ').slice(0, 16) : ''
})

function goDetail() {
  if (!props.product.id) return
  router.push({ name: 'product-detail', params: { id: props.product.id },
    query: router.currentRoute.value.name === 'products' ? router.currentRoute.value.query : {} })
}
</script>

<template>
  <el-card
    class="product-card"
    shadow="hover"
    :body-style="{ padding: '0' }"
    tabindex="0"
    :aria-label="`查看商品详情：${product.title || '未命名商品'}`"
    @click="goDetail"
    @keyup.enter.self="goDetail"
    @keydown.space.self.prevent="goDetail"
  >
    <div class="thumb">
      <el-image v-if="image" :src="image" :alt="product.title" fit="cover" lazy class="thumb-img">
        <template #placeholder>
          <div class="thumb-fallback">
            <el-icon><Picture /></el-icon>
          </div>
        </template>
        <template #error>
          <div class="thumb-fallback">
            <el-icon><Picture /></el-icon>
            <span>图片加载失败</span>
          </div>
        </template>
      </el-image>
      <div v-else class="thumb-fallback">
        <el-icon><Picture /></el-icon>
        <span>暂无图片</span>
      </div>

      <el-tag :type="statusMeta.type" effect="dark" size="small" class="status-tag">
        {{ statusMeta.text }}
      </el-tag>

      <button
        v-if="canFavorite"
        type="button"
        class="fav-btn"
        :class="{ active: localFavorited }"
        :title="localFavorited ? '取消收藏' : '收藏商品'"
        :disabled="toggling"
        @click.stop="onToggleFavorite"
      >
        <el-icon>
          <StarFilled v-if="localFavorited" />
          <Star v-else />
        </el-icon>
      </button>

      <div class="thumb-hover">查看详情</div>
    </div>

    <div class="card-body">
      <h3 class="title" :title="product.title">{{ product.title || '未命名商品' }}</h3>
      <ProductFacts :product="product" />
      <p class="desc">{{ product.description || '卖家还没有填写商品描述' }}</p>

      <div class="meta">
        <span class="price"><em>¥</em>{{ priceText }}<del v-if="Number(product.originalPrice) > Number(product.price)">¥{{ Number(product.originalPrice).toFixed(2) }}</del></span>
        <span class="time" :title="timeText">{{ timeText.slice(5,10) }}</span>
      </div>
    </div>
  </el-card>
</template>

<style scoped>
.price del { display:inline-block; margin-left:7px; font-size:13px; font-weight:400; color:#717d75; }
.product-card {
  height: 100%;
  border: 1px solid #e9ede8;
  border-radius: 17px;
  overflow: hidden;
  background: #fff;
  cursor: pointer;
  outline: none;
  transition: transform .22s ease, box-shadow .22s ease, border-color .22s ease;
}
.product-card:hover, .product-card:focus-visible {
  transform: translateY(-5px);
  border-color: #d7e4d9;
  box-shadow: 0 17px 34px rgba(31, 61, 42, .11);
}
.thumb { position: relative; height: 190px; overflow: hidden; background: #f0f3ef; }
.thumb-img { display: block; width: 100%; height: 100%; transition: transform .4s cubic-bezier(.2,.7,.2,1); }
.product-card:hover .thumb-img { transform: scale(1.055); }
.thumb-fallback { height: 100%; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; color: #a5b0a7; background: linear-gradient(145deg, #f5f7f3, #e9eee8); font-size: 11px; }
.thumb-fallback .el-icon { font-size: 28px; }
.status-tag { position: absolute; top: 11px; left: 11px; border: 1px solid rgba(255,255,255,.64); border-radius: 999px; box-shadow: 0 3px 10px rgba(30,50,35,.1); }
.fav-btn { position: absolute; top: 10px; right: 10px; z-index: 2; width: 34px; height: 34px; display: flex; align-items: center; justify-content: center; padding: 0; border: 1px solid rgba(231,236,231,.8); border-radius: 50%; color: #6e7a70; background: rgba(255,255,255,.94); cursor: pointer; box-shadow: 0 3px 10px rgba(31,50,35,.11); transition: color .2s ease, transform .2s ease, background .2s ease; }
.fav-btn:hover { transform: scale(1.08); color: #d98146; background: #fff; }
.fav-btn.active { color: #df7445; }
.fav-btn:disabled { cursor: wait; opacity: .65; }
.thumb-hover { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; color: white; background: rgba(21, 52, 34, .34); font-size: 12px; letter-spacing: 1px; opacity: 0; pointer-events: none; transition: opacity .22s ease; }
.product-card:hover .thumb-hover { opacity: 1; }
.card-body { display: flex; flex-direction: column; min-height: 142px; padding: 15px 16px 16px; }
.title { display: -webkit-box; overflow: hidden; color: #29372d; font-size: 14px; font-weight: 650; line-height: 1.55; -webkit-line-clamp: 1; -webkit-box-orient: vertical; }
.desc { display: -webkit-box; min-height: 38px; margin-top: 5px; overflow: hidden; color: #89938b; font-size: 11px; line-height: 1.7; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.meta { display: flex; flex-wrap:wrap; align-items: baseline; justify-content: space-between; gap: 8px; margin-top: auto; padding-top: 12px; }
.price { color: var(--sp-price); font-size: 20px; font-weight: 750; line-height: 1; letter-spacing: -.3px; }
.price em { margin-right: 1px; font-size: 12px; font-style: normal; }
.time { color: #a2aaa3; font-size: 12px; white-space: nowrap; }
@media (max-width: 760px) {
  .thumb { height: auto; aspect-ratio: 1.28; }
  .card-body { min-height: 130px; padding: 12px 12px 13px; }
  .title { font-size: 14px; }
  .desc { display:none; font-size: 12px; }
  .price { font-size: 18px; }
  .time { font-size: 11px; }
  .status-tag { top: 8px; left: 8px; }
  .fav-btn { top: 7px; right: 7px; width: 30px; height: 30px; }
}
@media (hover: none) { .thumb-hover { display: none; } }
@media (prefers-reduced-motion: reduce) { .product-card, .thumb-img, .fav-btn, .thumb-hover { transition: none; } }
</style>
