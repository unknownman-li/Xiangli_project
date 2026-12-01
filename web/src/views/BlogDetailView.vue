<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi } from '@/api'
import type { Blog, BlogComments } from '@/api/types'
import { imgUrl, plainText, splitImages, timeAgo } from '@/utils/format'
import { useUserStore } from '@/stores/user'
import EmptyBlock from '@/components/EmptyBlock.vue'
import Avatar from '@/components/Avatar.vue'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const blogId = String(route.params.id)

const blog = ref<Blog | null>(null)
const comments = ref<BlogComments[]>([])
const loading = ref(true)
const sending = ref(false)
const draft = ref('')
const liked = ref(false)
const likedCount = ref(0)
const replyTo = ref<{ parentId: number; answerId?: number; name: string } | null>(null)

const pics = ref<{ src: string; ok: boolean }[]>([])
watch(
  () => blog.value?.images,
  (v) => {
    pics.value = splitImages(v).map((src) => ({ src, ok: true }))
  }
)

const images = computed(() => pics.value.filter((p) => p.ok))
const roots = computed(() => comments.value.filter((c) => !c.parentId))
const repliesOf = (id: number) => comments.value.filter((c) => c.parentId === id)

async function loadComments() {
  try {
    const res = await blogApi.comments(blogId)
    comments.value = res.data ?? []
  } catch {
    comments.value = []
  }
}

function requireLogin() {
  if (store.isLogin) return true
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function toggleLike() {
  if (!requireLogin()) return
  try {
    await blogApi.like(blogId)
    liked.value = !liked.value
    likedCount.value = Math.max(0, likedCount.value + (liked.value ? 1 : -1))
    showToast(liked.value ? '已点赞' : '已取消')
  } catch {
    // ignore
  }
}

function startReply(root: BlogComments, target: BlogComments) {
  if (!requireLogin()) return
  replyTo.value = {
    parentId: root.id,
    answerId: target.id === root.id ? undefined : target.id,
    name: target.name || '这位探店员',
  }
}

async function send() {
  const content = draft.value.trim()
  if (!content) return
  if (!requireLogin()) return
  sending.value = true
  try {
    await blogApi.addComment({
      blogId: Number(blogId),
      content,
      parentId: replyTo.value?.parentId ?? 0,
      answerId: replyTo.value?.answerId,
    })
    draft.value = ''
    replyTo.value = null
    await loadComments()
    showToast('评论成功')
  } catch {
    // ignore
  } finally {
    sending.value = false
  }
}

onMounted(async () => {
  try {
    const res = await blogApi.detail(blogId)
    blog.value = res.data ?? null
    liked.value = Boolean(res.data?.isLike)
    likedCount.value = res.data?.liked ?? 0
  } catch {
    blog.value = null
  } finally {
    loading.value = false
  }
  // 评论接口需要登录，游客先不请求，避免被 401 弹走
  if (store.isLogin) await loadComments()
})
</script>

<template>
  <div class="page detail">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()">
      <template #title>探店笔记</template>
    </van-nav-bar>

    <div v-if="loading" class="section">
      <div class="sk-head">
        <div class="sk sk-avatar"></div>
        <div class="sk-body" style="gap: 6px">
          <div class="sk sk-line" style="width: 34%"></div>
          <div class="sk sk-line" style="width: 20%"></div>
        </div>
      </div>
      <div class="sk sk-line lg" style="width: 78%; height: 22px; margin-top: 18px"></div>
      <div class="sk sk-line" style="width: 96%; margin-top: 14px"></div>
      <div class="sk sk-line" style="width: 92%; margin-top: 8px"></div>
      <div class="sk sk-line" style="width: 70%; margin-top: 8px"></div>
      <div class="sk-pics" style="margin-top: 16px">
        <div class="sk"></div>
        <div class="sk"></div>
        <div class="sk"></div>
      </div>
    </div>

    <template v-else-if="blog">
      <article class="section post">
        <header class="author">
          <div @click="router.push(`/user/${blog.userId}`)">
            <Avatar :src="blog.icon" :name="blog.name" :size="36" />
          </div>
          <div class="who">
            <p class="nick">{{ blog.name || '匿名探店员' }}</p>
            <p class="time">{{ timeAgo(blog.createTime) }}</p>
          </div>
          <span v-if="blog.shopId" class="shop-link" @click="router.push(`/shop/${blog.shopId}`)">看店铺</span>
        </header>

        <h1 class="title">{{ blog.title }}</h1>
        <p class="content">{{ plainText(blog.content) }}</p>

        <div v-if="images.length" class="pics" :class="`pics--${Math.min(images.length, 3)}`">
          <img
            v-for="(p, i) in images"
            :key="i"
            :src="imgUrl(p.src)"
            loading="lazy"
            alt=""
            @error="p.ok = false"
          />
        </div>

        <div class="actions">
          <button class="act" :class="{ on: liked }" type="button" @click="toggleLike">
            <van-icon :name="liked ? 'like' : 'like-o'" />
            {{ likedCount }}
          </button>
          <span class="act plain">
            <van-icon name="comment-o" />
            {{ comments.length }}
          </span>
        </div>
      </article>

      <section class="section">
        <div class="section-head">
          <h2 class="section-title">评论</h2>
          <span class="section-more">{{ comments.length }} 条</span>
        </div>

        <div v-if="roots.length" class="comments">
          <div v-for="c in roots" :key="c.id" class="comment">
            <Avatar :src="c.icon" :name="c.name" :size="36" />
            <div class="c-body">
              <p class="c-name">{{ c.name || '巷里访客' }}</p>
              <p class="c-text">{{ c.content }}</p>
              <div class="c-meta">
                <span>{{ timeAgo(c.createTime) }}</span>
                <button type="button" @click="startReply(c, c)">回复</button>
              </div>

              <div v-if="repliesOf(c.id).length" class="replies">
                <div v-for="r in repliesOf(c.id)" :key="r.id" class="reply" @click="startReply(c, r)">
                  <span class="r-name">{{ r.name || '访客' }}</span>
                  <span v-if="r.answerName" class="r-to"> 回复 {{ r.answerName }}</span>
                  <span class="r-text">：{{ r.content }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <EmptyBlock
          v-else
          :text="store.isLogin ? '还没有人评论' : '登录后可以查看评论'"
          :hint="store.isLogin ? '来占个沙发，说说你的感受' : '登录后还能点赞、留言'"
        />
      </section>
    </template>

    <div v-else class="section">
      <EmptyBlock text="笔记不见了" hint="可能已被作者删除">
        <van-button size="small" round type="primary" @click="router.replace('/')">回首页</van-button>
      </EmptyBlock>
    </div>

    <div v-if="blog" class="composer">
      <div v-if="replyTo" class="replying">
        <span>回复 {{ replyTo.name }}</span>
        <button type="button" @click="replyTo = null">取消</button>
      </div>
      <div class="c-row">
        <input
          v-model="draft"
          :placeholder="replyTo ? `回复 ${replyTo.name}` : '说点什么…'"
          @keyup.enter="send"
        />
        <button type="button" :disabled="sending || !draft.trim()" @click="send">
          {{ sending ? '发送中' : '发送' }}
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.detail {
  padding-bottom: calc(96px + env(safe-area-inset-bottom));
}

.post {
  padding-top: 4px;
}

.author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar,
.c-avatar {
  width: 36px;
  height: 36px;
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

.avatar img,
.c-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.who {
  min-width: 0;
}

.nick {
  margin: 0;
  font-size: 13.5px;
  font-weight: 500;
}

.time {
  margin: 2px 0 0;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.shop-link {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--xl-primary);
  border: 1px solid rgba(228, 87, 46, 0.3);
  border-radius: 999px;
  padding: 4px 10px;
}

.title {
  margin: 16px 0 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 21px;
  font-weight: 500;
  line-height: 1.4;
}

.content {
  margin: 10px 0 0;
  font-size: 14px;
  line-height: 1.8;
  color: #3a352f;
  white-space: pre-wrap;
  word-break: break-word;
}

.pics {
  display: grid;
  gap: 6px;
  margin-top: 14px;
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
  aspect-ratio: 1 / 1;
  object-fit: cover;
  border-radius: 8px;
  display: block;
}

.pics--1 img {
  aspect-ratio: 4 / 3;
}

.actions {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-top: 18px;
  padding-top: 12px;
  border-top: 1px solid var(--xl-line);
}

.act {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--xl-line);
  background: #fff;
  color: var(--xl-ink-2);
  border-radius: 999px;
  padding: 6px 14px;
  font-size: 13px;
  font-family: inherit;
}

.act.on {
  border-color: rgba(228, 87, 46, 0.4);
  color: var(--xl-primary);
  background: var(--xl-primary-soft);
}

.act.plain {
  border: 0;
  background: transparent;
  padding: 6px 0;
}

.comments {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.comment {
  display: flex;
  gap: 10px;
}

.c-body {
  flex: 1;
  min-width: 0;
}

.c-name {
  margin: 0;
  font-size: 12.5px;
  color: var(--xl-ink-2);
}

.c-text {
  margin: 4px 0 0;
  font-size: 13.5px;
  line-height: 1.6;
  word-break: break-word;
}

.c-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 5px;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.c-meta button {
  border: 0;
  background: transparent;
  color: var(--xl-ink-3);
  font-size: 11px;
  padding: 0;
  font-family: inherit;
}

.replies {
  margin-top: 8px;
  padding: 8px 10px;
  background: #f7f3ee;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.reply {
  font-size: 12.5px;
  line-height: 1.6;
  color: #3a352f;
  word-break: break-word;
}

.r-name {
  color: var(--xl-ink-2);
}

.r-to {
  color: var(--xl-ink-3);
}

.composer {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: 480px;
  background: rgba(255, 255, 255, 0.98);
  border-top: 1px solid var(--xl-line);
  padding: 8px 14px calc(8px + env(safe-area-inset-bottom));
  box-sizing: border-box;
}

.replying {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 11px;
  color: var(--xl-ink-3);
  padding: 0 2px 6px;
}

.replying button {
  border: 0;
  background: transparent;
  color: var(--xl-primary);
  font-size: 11px;
  font-family: inherit;
}

.c-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.c-row input {
  flex: 1;
  height: 38px;
  border: 1px solid var(--xl-line);
  background: #faf8f5;
  border-radius: 999px;
  padding: 0 14px;
  font-size: 13px;
  font-family: inherit;
  outline: none;
  color: var(--xl-ink);
}

.c-row input:focus {
  border-color: rgba(228, 87, 46, 0.4);
  background: #fff;
}

.c-row button {
  flex: 0 0 auto;
  border: 0;
  background: var(--xl-primary);
  color: #fff;
  border-radius: 999px;
  padding: 9px 18px;
  font-size: 13px;
  font-family: inherit;
}

.c-row button:disabled {
  background: #e8e2db;
  color: #a9a19a;
}

:deep(.van-nav-bar) {
  background: var(--xl-bg);
}

:deep(.van-nav-bar::after) {
  border-bottom-color: var(--xl-line);
}
</style>
