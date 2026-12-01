<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi } from '@/api'
import type { Blog } from '@/api/types'
import BlogCard from '@/components/BlogCard.vue'
import EmptyBlock from '@/components/EmptyBlock.vue'

const router = useRouter()

const list = ref<Blog[]>([])
const lastId = ref(Date.now())
const offset = ref(0)
const loading = ref(false)
const busy = ref(false)
const finished = ref(false)
const refreshing = ref(false)
const firstLoading = ref(true)
const errorText = ref('')

// 后端每页固定取 2 条（reverseRangeByScoreWithScores limit 2），游标为 minTime + offset
async function onLoad() {
  // van-list 在触发 @load 前已把 loading 置 true，防重必须用独立标志
  if (busy.value || finished.value) return
  busy.value = true
  loading.value = true
  try {
    const res = await blogApi.ofFollow(lastId.value, offset.value)
    const page = res.data
    const items = page?.list ?? []
    if (!items.length) {
      finished.value = true
      return
    }
    list.value = list.value.concat(items)
    if (typeof page.minTime === 'number') lastId.value = page.minTime
    offset.value = page.offset ?? 0
    if (items.length < 2) finished.value = true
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

function resetCursor() {
  lastId.value = Date.now()
  offset.value = 0
  finished.value = false
  busy.value = false
  loading.value = false
  errorText.value = ''
}

async function reload(showSkeleton = true) {
  if (showSkeleton) firstLoading.value = true
  resetCursor()
  list.value = []
  await onLoad()
}

async function onRefresh() {
  await reload(false)
  refreshing.value = false
  showToast(errorText.value ? '刷新失败，稍后再试' : '已经是最新的了')
}

onMounted(() => {
  // 首屏骨架由 reload 驱动；van-list 在骨架消失后才挂载，之后交给它自己翻页
  reload()
})
</script>

<template>
  <div class="page feed">
    <header class="head">
      <p class="eyebrow">FOLLOWING</p>
      <h1>关注的人在探店</h1>
      <p class="sub">你在巷里关注的人，发的新笔记都会出现在这里。</p>
    </header>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <div v-if="firstLoading" class="list">
        <div v-for="i in 3" :key="i" class="sk-blog">
          <div class="sk-head">
            <div class="sk sk-avatar"></div>
            <div class="sk-body" style="gap: 6px">
              <div class="sk sk-line" style="width: 38%"></div>
              <div class="sk sk-line" style="width: 22%"></div>
            </div>
          </div>
          <div class="sk sk-line lg" style="width: 82%; margin-top: 14px"></div>
          <div class="sk sk-line" style="width: 96%; margin-top: 10px"></div>
          <div class="sk sk-line" style="width: 64%; margin-top: 8px"></div>
          <div class="sk-pics">
            <div class="sk"></div>
            <div class="sk"></div>
            <div class="sk"></div>
          </div>
        </div>
      </div>

      <van-list
        v-else
        v-model:loading="loading"
        :finished="finished"
        finished-text=""
        @load="onLoad"
      >
        <div class="list">
          <BlogCard v-for="b in list" :key="b.id" :blog="b" @click="router.push(`/blog/${b.id}`)" />
        </div>
      </van-list>

      <EmptyBlock
        v-if="!firstLoading && !loading && !list.length"
        :variant="errorText ? 'error' : 'empty'"
        :text="errorText || '关注列表还是空的'"
        :hint="errorText ? '检查一下后端服务是否正常' : '去首页逛逛，关注几个懂吃的探店员'"
        @retry="reload()"
      >
        <van-button
          v-if="!errorText"
          size="small"
          round
          type="primary"
          @click="router.replace('/')"
        >
          去首页看看
        </van-button>
      </EmptyBlock>
    </van-pull-refresh>
  </div>
</template>

<style scoped>
.head {
  padding: 26px 16px 14px;
  background: linear-gradient(170deg, #fbeae0 0%, var(--xl-bg) 75%);
}

.eyebrow {
  margin: 0 0 8px;
  font-size: 10px;
  letter-spacing: 0.2em;
  color: var(--xl-primary);
  font-weight: 500;
}

.head h1 {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 23px;
  font-weight: 500;
}

.sub {
  margin: 8px 0 0;
  font-size: 12.5px;
  color: var(--xl-ink-2);
  line-height: 1.6;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 6px 16px 0;
}
</style>
