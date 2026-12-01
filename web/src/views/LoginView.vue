<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { userApi } from '@/api'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const email = ref('')
const code = ref('')
const sending = ref(false)
const submitting = ref(false)
const countdown = ref(0)
let timer: number | undefined

const emailValid = computed(() => /^[\w.+-]+@[\w-]+\.[\w.-]+$/.test(email.value.trim()))
const canSend = computed(() => emailValid.value && countdown.value === 0 && !sending.value)

function startCountdown() {
  countdown.value = 60
  timer = window.setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) window.clearInterval(timer)
  }, 1000)
}

async function sendCode() {
  if (!canSend.value) return
  sending.value = true
  try {
    await userApi.sendCode(email.value.trim())
    showToast('验证码已发到邮箱')
    startCountdown()
  } catch {
    // 错误提示已由请求层统一处理
  } finally {
    sending.value = false
  }
}

async function submit() {
  if (!emailValid.value) {
    showToast('请填写正确的邮箱')
    return
  }
  if (!code.value.trim()) {
    showToast('请填写验证码')
    return
  }
  submitting.value = true
  try {
    await store.login(email.value.trim(), code.value.trim())
    showToast('欢迎回到巷里')
    router.replace((route.query.redirect as string) || '/')
  } catch {
    // ignore
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => window.clearInterval(timer))
</script>

<template>
  <div class="page page--flat login">
    <button class="back" type="button" @click="router.back()">
      <van-icon name="arrow-left" size="18" />
    </button>

    <header class="head">
      <p class="eyebrow">XIANG LI</p>
      <h1>登录巷里</h1>
      <p class="sub">一个邮箱就够了，验证码 2 分钟内有效。</p>
    </header>

    <div class="form">
      <label class="field">
        <span class="label">邮箱</span>
        <input v-model="email" type="email" inputmode="email" autocomplete="email" placeholder="you@example.com" />
      </label>

      <label class="field">
        <span class="label">验证码</span>
        <div class="inline">
          <input v-model="code" maxlength="8" placeholder="5 位验证码" autocomplete="one-time-code" />
          <button class="send" type="button" :disabled="!canSend" @click.prevent.stop="sendCode">
            {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
          </button>
        </div>
      </label>
    </div>

    <van-button
      class="submit"
      type="primary"
      block
      round
      size="large"
      :loading="submitting"
      loading-text="登录中"
      @click="submit"
    >
      进入巷里
    </van-button>

    <p class="note">首次登录会自动为你创建账号；验证码只用一次，登录后即失效。</p>
  </div>
</template>

<style scoped>
.login {
  padding: 0 24px;
  background: linear-gradient(170deg, #fbeae0 0%, var(--xl-bg) 45%);
}

.back {
  margin-top: 18px;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid var(--xl-line);
  background: rgba(255, 255, 255, 0.8);
  color: var(--xl-ink);
  display: flex;
  align-items: center;
  justify-content: center;
}

.head {
  margin-top: 36px;
}

.eyebrow {
  margin: 0 0 10px;
  font-size: 10px;
  letter-spacing: 0.22em;
  color: var(--xl-primary);
  font-weight: 500;
}

.head h1 {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 30px;
  font-weight: 500;
  letter-spacing: 0.02em;
}

.sub {
  margin: 10px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--xl-ink-2);
}

.form {
  margin-top: 36px;
}

.field {
  display: block;
  padding: 14px 0 12px;
  border-bottom: 1px solid #e2dbd3;
}

.field:focus-within {
  border-bottom-color: var(--xl-primary);
}

.label {
  display: block;
  font-size: 11px;
  letter-spacing: 0.1em;
  color: var(--xl-ink-3);
  margin-bottom: 8px;
}

.field input {
  width: 100%;
  border: 0;
  background: transparent;
  outline: none;
  font-size: 16px;
  color: var(--xl-ink);
  font-family: inherit;
  padding: 0;
}

.field input::placeholder {
  color: #c3bbb3;
}

.inline {
  display: flex;
  align-items: center;
  gap: 12px;
}

.send {
  flex: 0 0 auto;
  border: 0;
  background: transparent;
  color: var(--xl-primary);
  font-size: 13px;
  padding: 0;
  font-family: inherit;
}

.send:disabled {
  color: var(--xl-ink-3);
}

.submit {
  margin-top: 32px;
  height: 48px;
}

.note {
  margin: 18px 4px 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--xl-ink-3);
}
</style>
