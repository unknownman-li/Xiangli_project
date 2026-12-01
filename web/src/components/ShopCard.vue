<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Shop } from '@/api/types'
import { distanceText, imgUrl, priceText, scoreText, splitImages } from '@/utils/format'

const props = defineProps<{ shop: Shop }>()

const broken = ref(false)
const cover = computed(() => splitImages(props.shop.images)[0] || '')
const showCover = computed(() => Boolean(cover.value) && !broken.value)
const initial = computed(() => props.shop.name?.slice(0, 1) || '店')
</script>

<template>
  <article class="shop-card">
    <div class="thumb">
      <img v-if="showCover" :src="imgUrl(cover)" :alt="shop.name" loading="lazy" @error="broken = true" />
      <div v-else class="thumb-fallback">{{ initial }}</div>
    </div>
    <div class="body">
      <h3 class="name">{{ shop.name }}</h3>
      <div class="line">
        <span class="score">{{ scoreText(shop.score) }}</span>
        <span class="sep">·</span>
        <span class="area">{{ shop.area || '附近' }}</span>
        <span v-if="shop.distance" class="dist">{{ distanceText(shop.distance) }}</span>
      </div>
      <div class="line foot">
        <span class="price">{{ priceText(shop.avgPrice) }}</span>
        <span class="sold">已售 {{ shop.sold || 0 }}</span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.shop-card {
  display: flex;
  gap: 12px;
  padding: 10px;
  background: var(--xl-card);
  border: 1px solid var(--xl-line);
  border-radius: 14px;
}

.thumb {
  width: 92px;
  height: 92px;
  border-radius: 10px;
  overflow: hidden;
  flex: 0 0 auto;
  background: #f0ebe5;
}

.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 2px 0;
}

.name {
  margin: 0;
  font-size: 15px;
  font-weight: 500;
  line-height: 1.35;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.line {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--xl-ink-2);
  min-width: 0;
}

.area {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sep {
  color: var(--xl-ink-3);
}

.dist {
  margin-left: auto;
  color: var(--xl-ink-3);
  flex: 0 0 auto;
}

.foot {
  justify-content: space-between;
}

.sold {
  color: var(--xl-ink-3);
}
</style>
