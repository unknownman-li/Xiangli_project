<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import { blogApi, userApi } from '@/api'
import type { Blog, UserInfo } from '@/api/types'
import { imgUrl, splitImages, timeAgo } from '@/utils/format'
import { useUserStore } from '@/stores/user'
import EmptyBlock from '@/components/EmptyBlock.vue'
import Avatar from '@/components/Avatar.vue'

const router = useRouter()
const store = useUserStore()

const info = ref<UserInfo | null>(null)
const signCount = ref(0)
const signing = ref(false)

const blogs = ref<Blog[]>([])
const current = ref(1)
const loading = ref(false)
const busy = ref(false)
const finished = ref(false)
const ready = ref(false)
const blogsError = ref('')
const brokenCovers = ref(new Set<number>())
function onCoverError(id: number) {
  brokenCovers.value.add(id)
}

const nick = computed(() => store.profile?.nickName || '巷里访客')

/** 城市 · 简介，没有就整行不显示 */
const bio = computed(() => {
  const parts: string[] = []
  if (info.value?.city) parts.push(info.value.city)
  if (info.value?.introduce) parts.push(info.value.introduce)
  return parts.join(' · ')
})

function coverOf(b: Blog) {
  return splitImages(b.images)[0] || ''
}

async function loadBlogs() {
  // van-list 触发 @load 前已把 loading 置 true，防重必须用独立标志
  if (busy.value || finished.value) return
  busy.value = true
  loading.value = true
  try {
    const res = await blogApi.ofMe(current.value)
    const items = res.data ?? []
    blogs.value = blogs.value.concat(items)
    finished.value = items.length < 10
    current.value += 1
    blogsError.value = ''
  } catch {
    finished.value = true
    blogsError.value = '笔记没加载出来'
  } finally {
    busy.value = false
    loading.value = false
  }
}

function retryBlogs() {
  blogs.value = []
  current.value = 1
  finished.value = false
  busy.value = false
  blogsError.value = ''
  loadBlogs()
}

async function loadSign() {
  try {
    const res = await userApi.signCount()
    signCount.value = res.data ?? 0
  } catch {
    signCount.value = 0
  }
}

async function loadInfo() {
  const id = store.profile?.id
  if (!id) return
  try {
    const res = await userApi.info(id)
    info.value = res.data ?? null
  } catch {
    info.value = null
  }
}

async function sign() {
  if (signing.value) return
  signing.value = true
  try {
    await userApi.sign()
    showToast('签到成功，今天也来过巷里')
    await loadSign()
  } catch {
    // ignore
  } finally {
    signing.value = false
  }
}

function goFollows(type: 'followee' | 'fans') {
  const id = store.profile?.id
  if (!id) return
  router.push({
    path: `/user/${id}/follows`,
    query: type === 'fans' ? { tab: 'fans' } : {},
  })
}

async function logout() {
  try {
    await showConfirmDialog({ title: '退出登录', message: '下次再来要重新收验证码哦' })
  } catch {
    return
  }
  await store.logout()
  blogs.value = []
  info.value = null
  signCount.value = 0
  showToast('已退出')
}

onMounted(async () => {
  if (!store.isLogin) {
    ready.value = true
    return
  }
  await store.fetchMe()
  ready.value = true
  await Promise.all([loadInfo(), loadSign()])
})
</script>

<template>
  <div class="page mine">
    <template v-if="!store.isLogin">
      <div class="guest">
        <p class="eyebrow">XIANG LI</p>
        <h1>还没有登录</h1>
        <p class="sub">登录后可以签到、发笔记、关注喜欢的探店员。</p>
        <van-button type="primary" round block size="large" @click="router.push('/login')">登录 / 注册</van-button>
      </div>
    </template>

    <template v-else-if="!ready">
      <div class="head">
        <div class="sk" style="width: 62px; height: 62px; border-radius: 50%"></div>
        <div class="sk-body" style="gap: 8px">
          <div class="sk sk-line lg" style="width: 42%"></div>
          <div class="sk sk-line" style="width: 26%"></div>
        </div>
      </div>
      <section class="section">
        <div class="sk" style="height: 88px; border-radius: 14px"></div>
      </section>
      <section class="section">
        <div class="sk" style="height: 76px; border-radius: 14px"></div>
      </section>
      <section class="section">
        <div class="sk" style="height: 18px; width: 30%; margin-bottom: 12px"></div>
        <div class="sk-pics" style="grid-template-columns: 1fr 1fr; gap: 10px">
          <div class="sk" style="aspect-ratio: 1 / 1.1; border-radius: 12px"></div>
          <div class="sk" style="aspect-ratio: 1 / 1.1; border-radius: 12px"></div>
        </div>
      </section>
    </template>

    <template v-else>
      <header class="head">
        <Avatar :src="store.profile?.icon" :name="nick" :size="62" variant="plain" />
        <div class="who">
          <h1>{{ nick }}</h1>
          <p class="uid">巷里 ID · {{ store.profile?.id }}</p>
          <p v-if="bio" class="bio">{{ bio }}</p>
        </div>
        <button class="edit-entry" type="button" @click="router.push('/user/edit')">编辑</button>
      </header>

      <section class="section">
        <div class="sign card">
          <div class="sign-left">
            <p class="sign-num">{{ signCount }}<span>天</span></p>
            <p class="sign-label">连续签到</p>
          </div>
          <div class="sign-right">
            <p class="sign-tip">每天来一次，攒着你的巷里足迹</p>
            <van-button size="small" round type="primary" :loading="signing" @click="sign">签到</van-button>
          </div>
        </div>
      </section>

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

      <section class="section">
        <div class="section-head">
          <h2 class="section-title">我的笔记</h2>
          <span class="section-more" @click="router.push('/blog/edit')">写一篇</span>
        </div>

        <van-list v-model:loading="loading" :finished="finished" finished-text="" @load="loadBlogs">
          <div v-if="blogs.length" class="grid">
            <article v-for="b in blogs" :key="b.id" class="g-item" @click="router.push(`/blog/${b.id}`)">
              <div class="g-cover">
                <img
                  v-if="coverOf(b) && !brokenCovers.has(b.id)"
                  :src="imgUrl(coverOf(b))"
                  alt=""
                  loading="lazy"
                  @error="onCoverError(b.id)"
                />
                <div v-else class="thumb-fallback">{{ (b.title || '笔记').slice(0, 2) }}</div>
              </div>
              <p class="g-title">{{ b.title }}</p>
              <p class="g-meta">{{ b.liked || 0 }} 赞 · {{ timeAgo(b.createTime) }}</p>
            </article>
          </div>
        </van-list>

        <EmptyBlock
          v-if="!loading && !blogs.length"
          :variant="blogsError ? 'error' : 'empty'"
          :text="blogsError || '还没写过笔记'"
          :hint="blogsError ? '检查一下后端服务是否正常' : '把你去过的好店写下来，别人会感谢你的'"
          @retry="retryBlogs"
        >
          <van-button
            v-if="!blogsError"
            size="small"
            round
            type="primary"
            @click="router.push('/blog/edit')"
          >
            写第一篇
          </van-button>
        </EmptyBlock>
      </section>

      <section class="section">
        <button class="logout" type="button" @click="logout">退出登录</button>
      </section>
    </template>
  </div>
</template>

<style scoped>
.guest {
  padding: 80px 24px 0;
}

.eyebrow {
  margin: 0 0 10px;
  font-size: 10px;
  letter-spacing: 0.2em;
  color: var(--xl-primary);
  font-weight: 500;
}

.guest h1 {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 28px;
  font-weight: 500;
}

.guest .sub {
  margin: 12px 0 32px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--xl-ink-2);
}

.head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 30px 16px 18px;
  background: linear-gradient(170deg, #fbeae0 0%, var(--xl-bg) 80%);
}

.avatar {
  width: 62px;
  height: 62px;
  border-radius: 50%;
  overflow: hidden;
  background: #fff;
  border: 1px solid var(--xl-line);
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: 'Songti SC', serif;
  font-size: 24px;
  color: var(--xl-primary);
  flex: 0 0 auto;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.head h1 {
  margin: 0;
  font-size: 19px;
  font-weight: 500;
}

.uid {
  margin: 5px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
}

.who {
  flex: 1;
  min-width: 0;
}

.bio {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.55;
  color: var(--xl-ink-2);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.edit-entry {
  flex: 0 0 auto;
  border: 1px solid var(--xl-line);
  background: rgba(255, 255, 255, 0.85);
  color: var(--xl-ink-2);
  font-size: 12px;
  font-family: inherit;
  padding: 5px 12px;
  border-radius: 999px;
}

.sign {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px;
  gap: 12px;
}

.sign-num {
  margin: 0;
  font-size: 30px;
  font-weight: 500;
  color: var(--xl-primary);
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.sign-num span {
  font-size: 12px;
  margin-left: 3px;
  color: var(--xl-ink-2);
}

.sign-label {
  margin: 6px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
}

.sign-right {
  text-align: right;
}

.sign-tip {
  margin: 0 0 8px;
  font-size: 11.5px;
  color: var(--xl-ink-3);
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

.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.g-item {
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 12px;
  overflow: hidden;
}

.g-cover {
  height: 120px;
  background: #f0ebe5;
}

.g-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.g-title {
  margin: 8px 10px 0;
  font-size: 13px;
  line-height: 1.4;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.g-meta {
  margin: 4px 10px 10px;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.logout {
  width: 100%;
  height: 46px;
  border-radius: 999px;
  border: 1px solid var(--xl-line);
  background: #fff;
  color: var(--xl-ink-2);
  font-size: 14px;
  font-family: inherit;
}
</style>
