<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi, followApi, userApi } from '@/api'
import type { Blog, UserDTO, UserInfo } from '@/api/types'
import { imgUrl, splitImages, timeAgo } from '@/utils/format'
import { useUserStore } from '@/stores/user'
import EmptyBlock from '@/components/EmptyBlock.vue'
import Avatar from '@/components/Avatar.vue'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const userId = String(route.params.id)

const profile = ref<UserDTO | null>(null)
const info = ref<UserInfo | null>(null)
const isFollow = ref(false)
const following = ref(false)
const commons = ref<UserDTO[]>([])
const blogs = ref<Blog[]>([])
const loading = ref(true)
const brokenCovers = ref(new Set<number>())
function onCoverError(id: number) {
  brokenCovers.value.add(id)
}

const isSelf = computed(() => String(store.profile?.id ?? '') === userId)
const nick = computed(() => profile.value?.nickName || '巷里访客')

function coverOf(b: Blog) {
  return splitImages(b.images)[0] || ''
}

async function toggleFollow() {
  if (!store.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (following.value) return
  following.value = true
  try {
    await followApi.toggle(userId, !isFollow.value)
    isFollow.value = !isFollow.value
    if (info.value) {
      info.value.fans = Math.max(0, (info.value.fans ?? 0) + (isFollow.value ? 1 : -1))
    }
    showToast(isFollow.value ? '已关注' : '已取消关注')
  } catch {
    // ignore
  } finally {
    following.value = false
  }
}

function goFollows(type: 'followee' | 'fans') {
  // 关注列表接口需要登录态，未登录先回登录页，登录后原路返回
  if (!store.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  router.push({
    path: `/user/${userId}/follows`,
    query: type === 'fans' ? { tab: 'fans' } : {},
  })
}

onMounted(async () => {
  const tasks: Promise<unknown>[] = [
    userApi.profile(userId).then((r) => (profile.value = r.data ?? null)),
    userApi.info(userId).then((r) => (info.value = r.data ?? null)),
    blogApi.ofUser(userId, 1).then((r) => (blogs.value = r.data ?? [])),
  ]
  if (store.isLogin) {
    tasks.push(followApi.isFollow(userId).then((r) => (isFollow.value = Boolean(r.data))))
    tasks.push(followApi.commons(userId).then((r) => (commons.value = r.data ?? [])))
  }
  await Promise.allSettled(tasks)
  loading.value = false
})
</script>

<template>
  <div class="page page--flat profile">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()">
      <template #title>{{ nick }}</template>
    </van-nav-bar>

    <template v-if="loading">
      <div class="head">
        <div class="sk" style="width: 58px; height: 58px; border-radius: 50%"></div>
        <div class="sk-body" style="gap: 8px">
          <div class="sk sk-line lg" style="width: 44%"></div>
          <div class="sk sk-line" style="width: 28%"></div>
        </div>
      </div>
      <section class="section">
        <div class="sk" style="height: 76px; border-radius: 14px"></div>
      </section>
      <section class="section">
        <div class="sk sk-line" style="width: 26%; margin-bottom: 12px"></div>
        <div class="sk" style="height: 96px; border-radius: 12px"></div>
        <div class="sk" style="height: 96px; border-radius: 12px; margin-top: 10px"></div>
      </section>
    </template>

    <template v-else>
      <header class="head">
        <Avatar :src="profile?.icon" :name="nick" :size="58" variant="plain" />
        <div class="who">
          <h1>{{ nick }}</h1>
          <p class="meta">
            <span v-if="info?.city">{{ info.city }}</span>
            <span v-if="info?.city && info?.introduce" class="dot">·</span>
            <span v-if="info?.introduce" class="intro">{{ info.introduce }}</span>
          </p>
        </div>
        <van-button
          v-if="!isSelf"
          class="follow"
          size="small"
          round
          :type="isFollow ? 'default' : 'primary'"
          :loading="following"
          @click="toggleFollow"
        >
          {{ isFollow ? '已关注' : '关注' }}
        </van-button>
      </header>

      <section class="section">
        <div class="stats card">
          <button class="stat" type="button" @click="goFollows('followee')">
            <p class="num">{{ info?.followee ?? 0 }}</p>
            <p class="lab">关注</p>
          </button>
          <button class="stat" type="button" @click="goFollows('fans')">
            <p class="num">{{ info?.fans ?? 0 }}</p>
            <p class="lab">粉丝</p>
          </button>
          <div class="stat">
            <p class="num">{{ info?.blogCount ?? blogs.length }}</p>
            <p class="lab">笔记</p>
          </div>
          <div class="stat">
            <p class="num">{{ info?.likedCount ?? 0 }}</p>
            <p class="lab">获赞</p>
          </div>
        </div>
      </section>

      <section v-if="commons.length" class="section">
        <div class="section-head">
          <h2 class="section-title">你们共同关注</h2>
          <span class="section-more">{{ commons.length }} 人</span>
        </div>
        <div class="commons">
          <div v-for="u in commons" :key="u.id" class="common" @click="router.push(`/user/${u.id}`)">
            <Avatar :src="u.icon" :name="u.nickName" :size="44" />
            <span>{{ u.nickName }}</span>
          </div>
        </div>
      </section>

      <section class="section">
        <div class="section-head">
          <h2 class="section-title">TA 的笔记</h2>
        </div>
        <div v-if="blogs.length" class="list">
          <article v-for="b in blogs" :key="b.id" class="item" @click="router.push(`/blog/${b.id}`)">
            <div class="i-cover">
              <img
                v-if="coverOf(b) && !brokenCovers.has(b.id)"
                :src="imgUrl(coverOf(b))"
                alt=""
                loading="lazy"
                @error="onCoverError(b.id)"
              />
              <div v-else class="thumb-fallback">{{ (b.title || '笔记').slice(0, 2) }}</div>
            </div>
            <div class="i-body">
              <p class="i-title">{{ b.title }}</p>
              <p class="i-meta">{{ b.liked || 0 }} 赞 · {{ timeAgo(b.createTime) }}</p>
            </div>
          </article>
        </div>
        <EmptyBlock v-else text="还没有公开的笔记" hint="再等等，好内容值得等" />
      </section>
    </template>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 22px 16px 18px;
  background: linear-gradient(170deg, #fbeae0 0%, var(--xl-bg) 85%);
}

.avatar {
  width: 58px;
  height: 58px;
  border-radius: 50%;
  overflow: hidden;
  background: #fff;
  border: 1px solid var(--xl-line);
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: 'Songti SC', serif;
  font-size: 22px;
  color: var(--xl-primary);
  flex: 0 0 auto;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.who {
  flex: 1;
  min-width: 0;
}

.who h1 {
  margin: 0;
  font-size: 18px;
  font-weight: 500;
}

.meta {
  margin: 6px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
  display: flex;
  gap: 4px;
  min-width: 0;
}

.intro {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dot {
  color: var(--xl-ink-3);
}

.follow {
  flex: 0 0 auto;
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  padding: 16px 0;
}

.stat {
  text-align: center;
  border: 0;
  border-right: 1px solid var(--xl-line);
  background: transparent;
  font-family: inherit;
  padding: 0;
  color: inherit;
}

button.stat {
  cursor: pointer;
}

button.stat:active .num {
  color: var(--xl-primary);
}

.stat:last-child {
  border-right: 0;
}

.num {
  margin: 0;
  font-size: 18px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.lab {
  margin: 4px 0 0;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.commons {
  display: flex;
  gap: 14px;
  overflow-x: auto;
  padding-bottom: 4px;
  scrollbar-width: none;
}

.commons::-webkit-scrollbar {
  display: none;
}

.common {
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--xl-ink-2);
  max-width: 62px;
}

.c-avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  overflow: hidden;
  background: var(--xl-primary-soft);
  color: var(--xl-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
}

.c-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.item {
  display: flex;
  gap: 12px;
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 12px;
  padding: 10px;
}

.i-cover {
  width: 76px;
  height: 76px;
  border-radius: 8px;
  overflow: hidden;
  flex: 0 0 auto;
  background: #f0ebe5;
}

.i-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.i-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
}

.i-title {
  margin: 0;
  font-size: 14px;
  line-height: 1.4;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.i-meta {
  margin: 0;
  font-size: 11px;
  color: var(--xl-ink-3);
}

:deep(.van-nav-bar) {
  background: var(--xl-bg);
}
</style>
