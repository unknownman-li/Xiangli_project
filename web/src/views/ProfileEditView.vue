<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { uploadApi, userApi } from '@/api'
import { imgUrl } from '@/utils/format'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()

const nickName = ref('')
const icon = ref('')
const city = ref('')
const introduce = ref('')

const uploading = ref(false)
const saving = ref(false)
const loading = ref(true)

const nickLeft = computed(() => 20 - nickName.value.length)
const introLeft = computed(() => 128 - introduce.value.length)
const preview = computed(() => imgUrl(icon.value))

const initial = computed(() => (nickName.value || '巷').slice(0, 1))

const canSave = computed(() => nickName.value.trim().length > 0 && !uploading.value && !saving.value)

async function load() {
  try {
    await store.fetchMe()
    nickName.value = store.profile?.nickName || ''
    icon.value = store.profile?.icon || ''
    const id = store.profile?.id
    if (id) {
      const res = await userApi.info(id)
      city.value = res.data?.city || ''
      introduce.value = res.data?.introduce || ''
    }
  } catch {
    // 资料拉不到时仍允许编辑主表字段
  } finally {
    loading.value = false
  }
}

async function pickAvatar(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  if (!file.type.startsWith('image/')) {
    showToast('请选择图片文件')
    input.value = ''
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    showToast('图片不要超过 5MB')
    input.value = ''
    return
  }
  uploading.value = true
  try {
    const res = await uploadApi.avatar(file)
    icon.value = res.data || ''
    showToast('头像已上传，点右上角保存')
  } catch {
    // 错误提示由请求层处理
  } finally {
    uploading.value = false
    input.value = ''
  }
}

async function save() {
  if (!canSave.value) return
  const nick = nickName.value.trim()
  if (!nick) {
    showToast('昵称不能为空')
    return
  }
  saving.value = true
  try {
    const res = await userApi.updateProfile({
      nickName: nick,
      icon: icon.value,
      city: city.value.trim(),
      introduce: introduce.value.trim(),
    })
    // 后端已同步刷新 Redis 登录态，这里把本地 store 也更新掉
    if (res.data) store.profile = res.data
    showToast('资料已保存')
    router.back()
  } catch {
    // ignore
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page page--flat edit">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()">
      <template #title>编辑资料</template>
      <template #right>
        <button class="save" type="button" :disabled="!canSave" @click="save">
          {{ saving ? '保存中' : '保存' }}
        </button>
      </template>
    </van-nav-bar>

    <div class="body">
      <div class="avatar-block">
        <label class="avatar" :class="{ busy: uploading }">
          <img v-if="preview" :src="preview" alt="" />
          <span v-else class="glyph">{{ initial }}</span>
          <span v-if="uploading" class="mask">上传中</span>
          <input type="file" accept="image/*" hidden @change="pickAvatar" />
        </label>
        <p class="avatar-tip">点击更换头像</p>
      </div>

      <div class="fields">
        <label class="field">
          <span class="label">昵称</span>
          <div class="row">
            <input v-model="nickName" maxlength="20" placeholder="给自己起个名字" />
            <span class="count" :class="{ warn: nickLeft <= 3 }">{{ nickName.length }}/20</span>
          </div>
        </label>

        <label class="field">
          <span class="label">城市</span>
          <input v-model="city" maxlength="32" placeholder="常出没的地方，选填" />
        </label>

        <label class="field field--area">
          <span class="label">简介</span>
          <textarea
            v-model="introduce"
            rows="3"
            maxlength="128"
            placeholder="介绍一下你的口味偏好，选填"
          />
          <span class="count" :class="{ warn: introLeft <= 10 }">{{ introduce.length }}/128</span>
        </label>
      </div>

      <p class="note">昵称和头像会显示在你的笔记与评论里，修改后立即生效。</p>
    </div>
  </div>
</template>

<style scoped>
.edit {
  background: var(--xl-bg);
}

.save {
  border: 0;
  background: transparent;
  color: var(--xl-primary);
  font-size: 14px;
  font-family: inherit;
  padding: 0 4px;
}

.save:disabled {
  color: var(--xl-ink-3);
}

.body {
  padding: 8px 16px 40px;
}

.avatar-block {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 26px 0 22px;
}

.avatar {
  position: relative;
  width: 88px;
  height: 88px;
  border-radius: 50%;
  overflow: hidden;
  background: #fff;
  border: 1px solid var(--xl-line);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.glyph {
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 34px;
  color: var(--xl-primary);
}

.avatar.busy img,
.avatar.busy .glyph {
  opacity: 0.35;
}

.mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--xl-ink-2);
}

.avatar-tip {
  margin: 12px 0 0;
  font-size: 12px;
  color: var(--xl-ink-3);
}

.fields {
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 14px;
  padding: 4px 14px;
}

.field {
  display: block;
  padding: 14px 0;
  border-bottom: 1px solid var(--xl-line);
}

.field:last-child {
  border-bottom: 0;
}

.field--area {
  position: relative;
  padding-bottom: 24px;
}

.label {
  display: block;
  font-size: 11px;
  letter-spacing: 0.1em;
  color: var(--xl-ink-3);
  margin-bottom: 8px;
}

.field input,
.field textarea {
  width: 100%;
  border: 0;
  background: transparent;
  outline: none;
  font-size: 15px;
  color: var(--xl-ink);
  font-family: inherit;
  padding: 0;
  resize: none;
  box-sizing: border-box;
}

.field textarea {
  line-height: 1.7;
}

.field input::placeholder,
.field textarea::placeholder {
  color: #c3bbb3;
}

.row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.count {
  flex: 0 0 auto;
  font-size: 11px;
  color: var(--xl-ink-3);
  font-variant-numeric: tabular-nums;
}

.count.warn {
  color: var(--xl-primary);
}

.field--area .count {
  position: absolute;
  right: 0;
  bottom: 8px;
}

.note {
  margin: 16px 4px 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--xl-ink-3);
}

:deep(.van-nav-bar) {
  background: var(--xl-bg);
}
</style>
