<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi, shopApi, uploadApi } from '@/api'
import type { Shop } from '@/api/types'
import { imgUrl, splitImages } from '@/utils/format'

interface UpItem {
  url?: string
  file?: File
  status?: string
  message?: string
  path?: string
}

const PAGE_SIZE = 10

const router = useRouter()
const title = ref('')
const content = ref('')
const submitting = ref(false)
const fileList = ref<UpItem[]>([])

// —— 关联店铺 ——
const shopId = ref<number | null>(null)
const shopName = ref('')
const pickerOpen = ref(false)
const keyword = ref('')
const shopList = ref<Shop[]>([])
const shopPage = ref(1)
const shopLoading = ref(false)
const shopFinished = ref(false)
const shopBusy = ref(false)
let searchTimer: number | undefined

const uploading = computed(() => fileList.value.some((f) => f.status === 'uploading'))

async function afterRead(item: UpItem | UpItem[]) {
  const items = Array.isArray(item) ? item : [item]
  for (const it of items) {
    it.status = 'uploading'
    it.message = '上传中'
    try {
      const res = await uploadApi.image(it.file as File)
      it.path = res.data
      it.status = 'done'
      it.message = ''
    } catch {
      it.status = 'failed'
      it.message = '上传失败'
    }
  }
}

// van-list 触发 @load 前已把 loading 置 true，防重必须用独立标志
async function loadShops() {
  if (shopBusy.value || shopFinished.value) return
  shopBusy.value = true
  shopLoading.value = true
  try {
    const res = await shopApi.byName({
      name: keyword.value.trim() || undefined,
      current: shopPage.value,
    })
    const items = res.data ?? []
    shopList.value = shopList.value.concat(items)
    shopFinished.value = items.length < PAGE_SIZE
    shopPage.value += 1
  } catch {
    shopFinished.value = true
  } finally {
    shopBusy.value = false
    shopLoading.value = false
  }
}

function resetShops() {
  shopList.value = []
  shopPage.value = 1
  shopFinished.value = false
  shopBusy.value = false
}

function openPicker() {
  pickerOpen.value = true
  if (!shopList.value.length) {
    resetShops()
    loadShops()
  }
}

function onKeywordChange() {
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(() => {
    resetShops()
    loadShops()
  }, 300)
}

function choose(s: Shop) {
  shopId.value = s.id
  shopName.value = s.name
  pickerOpen.value = false
  keyword.value = ''
}

function clearShop() {
  shopId.value = null
  shopName.value = ''
}

function coverOf(s: Shop) {
  return splitImages(s.images)[0] || ''
}

async function submit() {
  if (!title.value.trim()) {
    showToast('给笔记起个标题')
    return
  }
  if (!content.value.trim()) {
    showToast('写点内容再发布')
    return
  }
  if (uploading.value) {
    showToast('图片还在上传，稍等一下')
    return
  }
  const paths = fileList.value.filter((f) => f.path).map((f) => f.path as string)
  submitting.value = true
  try {
    await blogApi.save({
      title: title.value.trim(),
      content: content.value.trim(),
      images: paths.join(','),
      shopId: shopId.value ?? undefined,
    })
    showToast('发布成功')
    router.replace('/user')
  } catch {
    // ignore
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => window.clearTimeout(searchTimer))
</script>

<template>
  <div class="page page--flat edit">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()">
      <template #title>写探店笔记</template>
      <template #right>
        <button class="publish" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '发布中' : '发布' }}
        </button>
      </template>
    </van-nav-bar>

    <div class="section">
      <input v-model="title" class="title-input" maxlength="40" placeholder="一句话说清这家店" />
      <p class="counter">{{ title.length }}/40</p>

      <textarea
        v-model="content"
        class="content-input"
        rows="7"
        maxlength="1000"
        placeholder="味道如何、环境怎样、有什么值得点的？写下来给后来的人看看。"
      />
      <p class="counter">{{ content.length }}/1000</p>

      <van-uploader v-model="fileList" :max-count="9" :after-read="afterRead" multiple />
      <p class="hint">最多 9 张图，第一张会作为封面</p>

      <div class="shop-field">
        <button class="shop-pick" type="button" @click="openPicker">
          <span class="label">关联店铺</span>
          <span class="value" :class="{ placeholder: !shopId }">
            {{ shopName || '选择一家店（选填）' }}
          </span>
          <van-icon name="arrow" size="14" class="arrow" />
        </button>
        <button v-if="shopId" class="clear" type="button" @click="clearShop">清除</button>
      </div>
      <p class="hint">关联后读者可以直接从笔记跳进店铺页</p>
    </div>

    <van-popup v-model:show="pickerOpen" position="bottom" round :style="{ height: '74%' }">
      <div class="picker">
        <div class="picker-head">
          <h3>选择店铺</h3>
          <button type="button" class="close" @click="pickerOpen = false">关闭</button>
        </div>

        <van-search
          v-model="keyword"
          class="search"
          placeholder="搜索店铺名称"
          shape="round"
          @update:model-value="onKeywordChange"
        />

        <div class="picker-list">
          <van-list
            v-model:loading="shopLoading"
            :finished="shopFinished"
            finished-text=""
            :immediate-check="false"
            @load="loadShops"
          >
            <button v-for="s in shopList" :key="s.id" type="button" class="shop-item" @click="choose(s)">
              <div class="thumb">
                <img v-if="coverOf(s)" :src="imgUrl(coverOf(s))" alt="" loading="lazy" />
                <span v-else class="thumb-fallback">{{ s.name.slice(0, 1) }}</span>
              </div>
              <div class="info">
                <p class="name">{{ s.name }}</p>
                <p class="addr">{{ s.area }}{{ s.area && s.address ? ' · ' : '' }}{{ s.address }}</p>
              </div>
              <van-icon v-if="shopId === s.id" name="success" size="18" color="#E4572E" />
            </button>
          </van-list>

          <p v-if="!shopLoading && !shopList.length" class="empty">
            没找到店铺，换个关键词试试
          </p>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<style scoped>
.edit {
  background: var(--xl-bg);
}

.publish {
  border: 0;
  background: transparent;
  color: var(--xl-primary);
  font-size: 14px;
  font-family: inherit;
  padding: 0 4px;
}

.publish:disabled {
  color: var(--xl-ink-3);
}

.title-input {
  width: 100%;
  border: 0;
  background: transparent;
  outline: none;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 22px;
  font-weight: 500;
  color: var(--xl-ink);
  padding: 4px 0;
}

.title-input::placeholder {
  color: #c3bbb3;
  font-size: 19px;
}

.content-input {
  width: 100%;
  border: 0;
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 12px;
  padding: 14px;
  font-size: 14px;
  line-height: 1.75;
  font-family: inherit;
  color: var(--xl-ink);
  outline: none;
  resize: none;
  box-sizing: border-box;
  margin-top: 14px;
}

.content-input:focus {
  border-color: rgba(228, 87, 46, 0.35);
}

.counter {
  margin: 6px 2px 0;
  text-align: right;
  font-size: 11px;
  color: var(--xl-ink-3);
}

.hint {
  margin: 8px 2px 0;
  font-size: 11px;
  color: var(--xl-ink-3);
  line-height: 1.6;
}

.shop-field {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 22px;
  border-top: 1px solid var(--xl-line);
  border-bottom: 1px solid var(--xl-line);
}

.shop-pick {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
  border: 0;
  background: transparent;
  padding: 14px 0;
  font-family: inherit;
  text-align: left;
}

.label {
  font-size: 13px;
  color: var(--xl-ink-2);
  flex: 0 0 auto;
}

.value {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  color: var(--xl-ink);
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.value.placeholder {
  color: #c3bbb3;
}

.arrow {
  color: var(--xl-ink-3);
  flex: 0 0 auto;
}

.clear {
  flex: 0 0 auto;
  border: 0;
  background: transparent;
  color: var(--xl-ink-3);
  font-size: 12px;
  font-family: inherit;
  padding: 4px 0 4px 6px;
}

:deep(.van-uploader) {
  margin-top: 18px;
}

:deep(.van-uploader__upload),
:deep(.van-uploader__preview-image) {
  border-radius: 10px;
  background: #fff;
  border: 1px solid var(--xl-line);
}

:deep(.van-nav-bar) {
  background: var(--xl-bg);
}

/* —— 店铺选择弹层 —— */
.picker {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 16px 6px;
}

.picker-head h3 {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 17px;
  font-weight: 500;
}

.close {
  border: 0;
  background: transparent;
  color: var(--xl-ink-3);
  font-size: 13px;
  font-family: inherit;
}

.search {
  padding: 6px 8px 10px;
  background: transparent;
}

.picker-list {
  flex: 1;
  overflow-y: auto;
  padding: 0 12px 24px;
  -webkit-overflow-scrolling: touch;
}

.shop-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 8px;
  border: 0;
  background: transparent;
  border-bottom: 1px solid var(--xl-line);
  font-family: inherit;
  text-align: left;
}

.thumb {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  overflow: hidden;
  background: #f0ebe5;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
}

.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.info {
  flex: 1;
  min-width: 0;
}

.name {
  margin: 0;
  font-size: 14px;
  color: var(--xl-ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.addr {
  margin: 4px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty {
  margin: 40px 0 0;
  text-align: center;
  font-size: 13px;
  color: var(--xl-ink-3);
}
</style>
