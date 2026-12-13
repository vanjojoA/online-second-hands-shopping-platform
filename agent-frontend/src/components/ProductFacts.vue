<script setup>
import { categories, conditions } from '@/utils/catalog'
defineProps({ product: { type: Object, required: true } })
</script>

<template>
  <div v-if="product.categoryId || product.conditionLevel || product.tradeLocation" class="facts">
    <span v-if="categories[product.categoryId]">{{ categories[product.categoryId] }}</span>
    <span v-if="conditions[product.conditionLevel]">{{ conditions[product.conditionLevel] }}</span>
    <small v-if="product.tradeLocation" :title="product.tradeLocation">
      <el-icon><Location /></el-icon>{{ product.tradeLocation }}
    </small>
  </div>
</template>

<style scoped>
.facts { display:flex; flex-wrap:wrap; gap:6px; align-items:center; margin:10px 0; font-size:12px; }
span { padding:3px 7px; border-radius:5px; color:#235b42; background:#e9f5ed; }
span + span { color:#855425; background:#fff3df; }
small { font-size:inherit; color:#58675e; overflow-wrap:anywhere; }
.el-icon { vertical-align:middle; margin-right:3px; }
</style>
