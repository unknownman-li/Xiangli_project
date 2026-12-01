<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { followApi } from '@/api'
import type { UserDTO } from '@/api/types'
import EmptyBlock from '@/components/EmptyBlock.vue'
import Avatar from '@/components/Avatar.vue'

type Tab = 'followee' | 'fans'

const PAGE_SIZE = 10

const route = useRoute()
const router = useRouter()

const userId = computed(() => String(route.params.id ?? ''))
const tab = ref<Tab>(route.query.tab === 'fans' ? 'fans' : 'followee')

const users = ref<UserDTO[]>([])
const current = ref(1)
const loading = ref(false)
const finished = ref(false)
const busy = ref(false)
const errorText = ref('')
const firstLoading = ref(true)

const title = computed(() => (tab.value === 'followee' ? '关注' : '粉丝'))
const emptyText = computed(() => (tab.value === 'followee' ? '还没有关注任何人' : '还没有粉丝'))
const emptyHint = computed(() =>
  tab.value === 'followee' ? '去首页逛逛，遇到喜欢的探店员就关注' : '多写几篇探店笔记，会有人来的',
)

async function load() {
  // van-list 触发 @load 前已把 loading 置 true，防重必须用独立标志
  if (busy.value || finished.value) return
  busy.value = true
  loading.value = true
  try {
    const res = await followApi.list(userId.value, tab.value, current.value)
    const items = res.data ?? []
    users.value = users.value.concat(items)
    finished.value = items.length < PAGE_SIZE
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

function reset() {
  users.value = []
  current.value = 1
  finished.value = false
  busy.value = false
  errorText.value = ''
  firstLoading.value = true
}

function switchTab(next: Tab) {
  if (tab.value === next) return
  tab.value = next
  router.replace({ query: next === 'fans' ? { tab: 'fans' } : {} })
  reset()
  load()
}

onMounted(load)

// 直接改地址栏的 ?tab= 也要生效
watch(
  () => route.query.tab,
  (v) => {
    const next: Tab = v === 'fans' ? 'fans' : 'followee'
    if (next !== tab.value) {
      tab.value = next
      reset()
      load()
    }
  },
)
</script>

<template>
  <div class="page page--flat list-page">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()">
      <template #title>{{ title }}</template>
    </van-nav-bar>

    <div class="tabs">
      <button
        v-for="t in (['followee', 'fans'] as Tab[])"
        :key="t"
        type="button"
        class="tab"
        :class="{ on: tab === t }"
        @click="switchTab(t)"
      >
        {{ t === 'followee' ? '关注' : '粉丝' }}
      </button>
    </div>

    <div v-if="firstLoading" class="sk-wrap">
      <div v-for="i in 6" :key="i" class="sk-row">
        <div class="sk" style="width: 46px; height: 46px; border-radius: 50%"></div>
        <div class="sk-body" style="gap: 8px">
          <div class="sk sk-line" style="width: 42%"></div>
          <div class="sk sk-line" style="width: 24%"></div>
        </div>
      </div>
    </div>

    <template v-else>
      <van-list
        v-model:loading="loading"
        :finished="finished"
        finished-text=""
        :immediate-check="false"
        @load="load"
      >
        <button
          v-for="u in users"
          :key="u.id"
          type="button"
          class="row"
          @click="router.push(`/user/${u.id}`)"
        >
          <Avatar :src="u.icon" :name="u.nickName" :size="46" variant="plain" />
          <span class="who">{{ u.nickName || '巷里用户' }}</span>
          <van-icon name="arrow" size="14" class="arrow" />
        </button>
      </van-list>

      <EmptyBlock
        v-if="!loading && !users.length"
        :variant="errorText ? 'error' : 'empty'"
        :text="errorText || emptyText"
        :hint="errorText ? '检查一下后端服务是否正常' : emptyHint"
        @retry="reset(); load()"
      />
    </template>
  </div>
</template>

<style scoped>
.list-page {
  background: var(--xl-bg);
  min-height: 100vh;
}

.tabs {
  display: flex;
  gap: 22px;
  padding: 10px 20px 6px;
}

.tab {
  border: 0;
  background: transparent;
  font-family: inherit;
  font-size: 14px;
  color: var(--xl-ink-3);
  padding: 6px 0;
  position: relative;
}

.tab.on {
  color: var(--xl-ink);
  font-weight: 500;
}

.tab.on::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: 0;
  width: 18px;
  height: 2px;
  margin-left: -9px;
  border-radius: 2px;
  background: var(--xl-primary);
}

.row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border: 0;
  background: transparent;
  border-bottom: 1px solid var(--xl-line);
  font-family: inherit;
  text-align: left;
}

.who {
  flex: 1;
  min-width: 0;
  font-size: 14.5px;
  color: var(--xl-ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.arrow {
  color: var(--xl-ink-3);
  flex: 0 0 auto;
}

.sk-wrap {
  padding: 4px 0;
}

.sk-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
}

:deep(.van-nav-bar) {
  background: var(--xl-bg);
}
</style>
