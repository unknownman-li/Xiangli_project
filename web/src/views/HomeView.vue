<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi, shopApi } from '@/api'
import type { Blog, Shop, ShopType } from '@/api/types'
import { imgUrl, splitImages } from '@/utils/format'
import ShopCard from '@/components/ShopCard.vue'
import EmptyBlock from '@/components/EmptyBlock.vue'

const router = useRouter()
const PAGE_SIZE = 5

const types = ref<ShopType[]>([])
const activeType = ref(0)
const keyword = ref('')
const searching = ref(false)

const shops = ref<Shop[]>([])
const current = ref(1)
const loading = ref(false)
const busy = ref(false)
const finished = ref(false)
const refreshing = ref(false)
const errorText = ref('')
const firstLoading = ref(true)
const listRef = ref<{ check: () => void } | null>(null)

const coords = ref<{ x: number; y: number } | null>(null)
const locating = ref(false)

const hotBlogs = ref<Blog[]>([])

// 分类图标原本放在 Nginx 静态目录，仓库里没有，加载失败就退化成文字
const failedIcons = ref(new Set<number>())
function onIconError(id: number) {
  failedIcons.value.add(id)
}

// 历史笔记图片随旧目录丢失，加载失败同样退化成文字块
const brokenCovers = ref(new Set<number>())
function onCoverError(id: number) {
  brokenCovers.value.add(id)
}

function cover(b: Blog) {
  return splitImages(b.images)[0] || ''
}

async function fetchPage(page: number) {
  const res =
    searching.value && keyword.value.trim()
      ? await shopApi.byName({ name: keyword.value.trim(), current: page })
      : activeType.value
        ? await shopApi.byType({ typeId: activeType.value, current: page, ...(coords.value ?? {}) })
        : // 分类还没回来时的兜底：直接按名字查全部
          await shopApi.byName({ current: page })
  return res.data ?? []
}

async function onLoad() {
  // 注意：van-list 触发 @load 前已把 loading 置为 true，这里不能用 loading 防重
  if (busy.value || finished.value) return
  busy.value = true
  loading.value = true
  try {
    const list = await fetchPage(current.value)
    shops.value = shops.value.concat(list)
    finished.value = list.length < PAGE_SIZE
    current.value += 1
    errorText.value = ''
  } catch {
    finished.value = true
    errorText.value = '没加载出来'
  } finally {
    busy.value = false
    loading.value = false
    firstLoading.value = false
  }
}

/** 重新拉第一页；showSkeleton=false 用于下拉刷新，避免内容闪空 */
async function reload(showSkeleton = true) {
  if (showSkeleton) firstLoading.value = true
  busy.value = false
  loading.value = false
  finished.value = false
  errorText.value = ''
  try {
    const list = await fetchPage(1)
    shops.value = list
    finished.value = list.length < PAGE_SIZE
    current.value = 2
  } catch {
    if (showSkeleton) shops.value = []
    finished.value = true
    errorText.value = '没加载出来'
  } finally {
    firstLoading.value = false
    // 首屏内容不足一屏时（大屏/少数据），让 van-list 自己补一页
    nextTick(() => listRef.value?.check())
  }
}

function pickType(id: number) {
  if (activeType.value === id && !searching.value) return
  activeType.value = id
  searching.value = false
  keyword.value = ''
  reload()
}

function onSearch() {
  searching.value = Boolean(keyword.value.trim())
  reload()
}

async function onRefresh() {
  await reload(false)
  refreshing.value = false
  showToast(errorText.value ? '刷新失败，稍后再试' : '已经是最新的了')
}

function locate() {
  if (!('geolocation' in navigator)) {
    showToast('当前浏览器不支持定位')
    return
  }
  locating.value = true
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      coords.value = { x: pos.coords.longitude, y: pos.coords.latitude }
      locating.value = false
      showToast('已按距离排序')
      resetList()
    },
    () => {
      locating.value = false
      showToast('定位失败，先看看全部好店')
    },
    { timeout: 8000, maximumAge: 60_000 }
  )
}

onMounted(async () => {
  try {
    const res = await shopApi.types()
    types.value = res.data ?? []
    if (types.value.length) activeType.value = types.value[0].id
  } catch {
    // 分类失败不阻塞主列表
  }
  try {
    const res = await blogApi.hot(1)
    hotBlogs.value = (res.data ?? []).slice(0, 8)
  } catch {
    hotBlogs.value = []
  }
  // 分类就绪后再拉第一页，避免带着 typeId=0 请求出空列表
  reload()
})
</script>

<template>
  <div class="page home">
    <header class="hero">
      <div class="top">
        <div class="brand">
          <p class="eyebrow">巷里 · XIANG LI</p>
          <h1>发现身边的好店</h1>
        </div>
        <button class="loc" type="button" @click="locate">
          <van-loading v-if="locating" size="12" color="#ffffff" />
          <van-icon v-else :name="coords ? 'aim' : 'location-o'" />
          <span>{{ coords ? '附近 5km' : '开启定位' }}</span>
        </button>
      </div>

      <van-search
        v-model="keyword"
        shape="round"
        placeholder="搜店名，比如 湘菜 / 咖啡"
        @search="onSearch"
        @clear="onSearch"
      />
      <p class="hint">{{ searching ? `「${keyword}」的搜索结果` : '今日精选 · 店主与探店员一起推荐' }}</p>
    </header>

    <nav v-if="types.length" class="cats">
      <button
        v-for="t in types"
        :key="t.id"
        type="button"
        class="cat"
        :class="{ on: t.id === activeType && !searching }"
        @click="pickType(t.id)"
      >
        <span class="cat-ico">
          <img
            v-if="!failedIcons.has(t.id)"
            :src="imgUrl(t.icon)"
            :alt="t.name"
            @error="onIconError(t.id)"
          />
          <span v-else class="cat-glyph">{{ t.name.slice(0, 1) }}</span>
        </span>
        <span class="cat-name">{{ t.name }}</span>
      </button>
    </nav>

    <section v-if="hotBlogs.length && !searching" class="section">
      <div class="section-head">
        <h2 class="section-title">大家在巷里聊</h2>
        <span class="section-more">探店笔记</span>
      </div>
      <div class="strip">
        <article v-for="b in hotBlogs" :key="b.id" class="strip-card" @click="router.push(`/blog/${b.id}`)">
          <div class="strip-img">
            <img
              v-if="cover(b) && !brokenCovers.has(b.id)"
              :src="imgUrl(cover(b))"
              alt=""
              loading="lazy"
              @error="onCoverError(b.id)"
            />
            <div v-else class="thumb-fallback">{{ (b.title || '笔记').slice(0, 2) }}</div>
          </div>
          <p class="strip-title">{{ b.title }}</p>
          <p class="strip-meta">{{ b.name || '探店员' }} · {{ b.liked || 0 }} 赞</p>
        </article>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <h2 class="section-title">{{ searching ? '搜索结果' : coords ? '附近好店' : '值得一去' }}</h2>
        <span v-if="!firstLoading" class="section-more">{{ shops.length }} 家</span>
      </div>

      <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
        <div v-if="firstLoading" class="list">
          <div v-for="i in 3" :key="i" class="sk-shop">
            <div class="sk sk-thumb"></div>
            <div class="sk-body">
              <div class="sk sk-line lg" style="width: 58%"></div>
              <div class="sk sk-line" style="width: 44%"></div>
              <div class="sk sk-line" style="width: 32%"></div>
            </div>
          </div>
        </div>

        <van-list
          v-else
          ref="listRef"
          v-model:loading="loading"
          :finished="finished"
          :immediate-check="false"
          finished-text=""
          @load="onLoad"
        >
          <div class="list">
            <ShopCard v-for="s in shops" :key="s.id" :shop="s" @click="router.push(`/shop/${s.id}`)" />
          </div>
        </van-list>

        <EmptyBlock
          v-if="!firstLoading && !loading && !shops.length"
          :variant="errorText ? 'error' : 'empty'"
          :text="errorText || (searching ? '没有找到这家店' : '这个分类还没有店铺')"
          :hint="errorText ? '检查一下后端服务是否正常' : '换个分类看看，或者直接搜店名'"
          @retry="reload()"
        />
      </van-pull-refresh>
    </section>

    <button class="fab" type="button" @click="router.push('/blog/edit')">
      <van-icon name="edit" size="20" />
    </button>
  </div>
</template>

<style scoped>
.hero {
  padding: 20px 16px 8px;
  background: linear-gradient(165deg, #fbeae0 0%, #f7f0e9 60%, var(--xl-bg) 100%);
}

.top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.eyebrow {
  margin: 0 0 6px;
  font-size: 10px;
  letter-spacing: 0.18em;
  color: var(--xl-primary);
  font-weight: 500;
}

.brand h1 {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 25px;
  font-weight: 500;
  letter-spacing: 0.02em;
  line-height: 1.25;
}

.loc {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid rgba(228, 87, 46, 0.28);
  background: rgba(255, 255, 255, 0.75);
  color: var(--xl-primary);
  font-size: 12px;
  flex: 0 0 auto;
}

.hint {
  margin: 4px 4px 0;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.cats {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 4px 0;
  padding: 14px 8px 4px;
}

.cat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 8px 2px;
  border: 0;
  background: transparent;
  color: var(--xl-ink-2);
  font-size: 11px;
  line-height: 1.2;
}

.cat-ico {
  width: 44px;
  height: 44px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid var(--xl-line);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  transition: border-color 0.15s ease;
}

.cat-ico img {
  width: 26px;
  height: 26px;
  object-fit: contain;
}

.cat-glyph {
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 17px;
  color: var(--xl-primary);
  line-height: 1;
}

.cat.on .cat-ico {
  border-color: var(--xl-primary);
  background: var(--xl-primary-soft);
}

.cat.on .cat-name {
  color: var(--xl-primary);
  font-weight: 500;
}

.cat-name {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.strip {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding-bottom: 4px;
  scrollbar-width: none;
}

.strip::-webkit-scrollbar {
  display: none;
}

.strip-card {
  flex: 0 0 132px;
}

.strip-img {
  width: 132px;
  height: 96px;
  border-radius: 10px;
  overflow: hidden;
  background: #f0ebe5;
}

.strip-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.strip-title {
  margin: 8px 0 0;
  font-size: 12.5px;
  line-height: 1.4;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.strip-meta {
  margin: 4px 0 0;
  font-size: 11px;
  color: var(--xl-ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.fab {
  position: fixed;
  right: 16px;
  bottom: calc(76px + env(safe-area-inset-bottom));
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 0;
  background: var(--xl-primary);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 18px rgba(228, 87, 46, 0.32);
  z-index: 20;
}

@media (min-width: 481px) {
  .fab {
    right: calc(50vw - 224px);
  }
}

:deep(.van-search) {
  padding: 0;
  margin-top: 14px;
  background: transparent;
}

:deep(.van-search__content) {
  background: #fff;
  border: 1px solid var(--xl-line);
}

:deep(.van-field__control) {
  font-size: 13px;
}
</style>
