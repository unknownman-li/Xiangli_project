<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Blog } from '@/api/types'
import { imgUrl, plainText, splitImages, timeAgo } from '@/utils/format'
import Avatar from './Avatar.vue'

const props = defineProps<{ blog: Blog; compact?: boolean }>()

const pics = ref<{ src: string; ok: boolean }[]>([])
watch(
  () => props.blog.images,
  (v) => {
    pics.value = splitImages(v).map((src) => ({ src, ok: true }))
  },
  { immediate: true }
)

const shown = computed(() => pics.value.filter((p) => p.ok).slice(0, 3))
</script>

<template>
  <article class="blog-card">
    <div class="head">
      <Avatar :src="blog.icon" :name="blog.name" :size="34" />
      <div class="who">
        <p class="nick">{{ blog.name || '匿名探店员' }}</p>
        <p class="time">{{ timeAgo(blog.createTime) }}</p>
      </div>
    </div>

    <h3 v-if="blog.title" class="title">{{ blog.title }}</h3>
    <p v-if="!compact && blog.content" class="excerpt">{{ plainText(blog.content) }}</p>

    <div v-if="shown.length" class="pics" :class="`pics--${shown.length}`">
      <img
        v-for="(p, i) in shown"
        :key="i"
        :src="imgUrl(p.src)"
        loading="lazy"
        alt=""
        @error="p.ok = false"
      />
    </div>

    <div class="foot">
      <span class="stat">
        <van-icon name="like-o" />
        {{ blog.liked || 0 }}
      </span>
      <span class="stat">
        <van-icon name="comment-o" />
        {{ blog.comments || 0 }}
      </span>
    </div>
  </article>
</template>

<style scoped>
.blog-card {
  background: var(--xl-card);
  border: 1px solid var(--xl-line);
  border-radius: 14px;
  padding: 14px;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  overflow: hidden;
  background: var(--xl-primary-soft);
  color: var(--xl-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  flex: 0 0 auto;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.who {
  min-width: 0;
}

.nick {
  margin: 0;
  font-size: 13px;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.time {
  margin: 2px 0 0;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.title {
  margin: 12px 0 0;
  font-size: 15px;
  font-weight: 500;
  line-height: 1.45;
}

.excerpt {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--xl-ink-2);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.pics {
  display: grid;
  gap: 6px;
  margin-top: 10px;
}

.pics--1 {
  grid-template-columns: 1fr;
}

.pics--2 {
  grid-template-columns: 1fr 1fr;
}

.pics--3 {
  grid-template-columns: repeat(3, 1fr);
}

.pics img {
  width: 100%;
  height: 100%;
  aspect-ratio: 1 / 1;
  object-fit: cover;
  border-radius: 8px;
  display: block;
}

.pics--1 img {
  aspect-ratio: 4 / 3;
}

.foot {
  display: flex;
  gap: 18px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--xl-line);
  color: var(--xl-ink-3);
  font-size: 12px;
}

.stat {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
</style>
