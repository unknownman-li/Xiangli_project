<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { blogApi, uploadApi } from '@/api'

interface UpItem {
  url?: string
  file?: File
  status?: string
  message?: string
  path?: string
}

const router = useRouter()
const title = ref('')
const content = ref('')
const shopId = ref('')
const submitting = ref(false)
const fileList = ref<UpItem[]>([])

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
      shopId: shopId.value ? Number(shopId.value) : undefined,
    })
    showToast('发布成功')
    router.replace('/user')
  } catch {
    // ignore
  } finally {
    submitting.value = false
  }
}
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
        <span class="label">关联店铺 ID</span>
        <input v-model="shopId" inputmode="numeric" placeholder="选填，比如 1" />
      </div>
      <p class="hint">填了之后读者可以直接从笔记跳进店铺页</p>
    </div>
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
  gap: 12px;
  margin-top: 22px;
  padding: 12px 0;
  border-top: 1px solid var(--xl-line);
  border-bottom: 1px solid var(--xl-line);
}

.label {
  font-size: 13px;
  color: var(--xl-ink-2);
  flex: 0 0 auto;
}

.shop-field input {
  flex: 1;
  border: 0;
  background: transparent;
  outline: none;
  font-size: 14px;
  font-family: inherit;
  text-align: right;
  color: var(--xl-ink);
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
</style>
