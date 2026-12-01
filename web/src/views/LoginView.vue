<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { userApi } from '@/api'
import { useUserStore } from '@/stores/user'

type Mode = 'email' | 'phone'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const mode = ref<Mode>('email')
const account = ref('')
const code = ref('')
const sending = ref(false)
const submitting = ref(false)
const countdown = ref(0)
/** 模拟短信通道下后端会把验证码带回，这里展示出来便于自测 */
const devHint = ref('')
let timer: number | undefined

const EMAIL_RE = /^[\w.+-]+@[\w-]+\.[\w.-]+$/
const PHONE_RE = /^1[3-9]\d{9}$/

const accountValid = computed(() =>
  mode.value === 'email' ? EMAIL_RE.test(account.value.trim()) : PHONE_RE.test(account.value.trim()),
)
const canSend = computed(() => accountValid.value && countdown.value === 0 && !sending.value)

const label = computed(() => (mode.value === 'email' ? '邮箱' : '手机号'))
const subText = computed(() =>
  mode.value === 'email' ? '用邮箱收验证码，2 分钟内有效。' : '用手机号收验证码，2 分钟内有效。',
)

function startCountdown() {
  countdown.value = 60
  timer = window.setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) window.clearInterval(timer)
  }, 1000)
}

function switchMode(next: Mode) {
  if (mode.value === next) return
  mode.value = next
  // 换通道等于换账号，输入和倒计时都重置，否则会被上一个账号的限流挡住
  account.value = ''
  code.value = ''
  devHint.value = ''
  window.clearInterval(timer)
  countdown.value = 0
}

async function sendCode() {
  if (!canSend.value) return
  sending.value = true
  try {
    const res = await userApi.sendCode(account.value.trim())
    const dev = typeof res.data === 'string' && res.data ? res.data : ''
    if (dev) {
      // 手机号走模拟短信通道：直接填入，省得去翻后端日志
      devHint.value = dev
      code.value = dev
      showToast('验证码已自动填入')
    } else {
      showToast(mode.value === 'email' ? '验证码已发到邮箱' : '验证码已发送')
    }
    startCountdown()
  } catch {
    // 错误提示已由请求层统一处理
  } finally {
    sending.value = false
  }
}

async function submit() {
  if (!accountValid.value) {
    showToast(mode.value === 'email' ? '请填写正确的邮箱' : '请填写正确的手机号')
    return
  }
  if (!code.value.trim()) {
    showToast('请填写验证码')
    return
  }
  submitting.value = true
  try {
    await store.login(account.value.trim(), code.value.trim())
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
      <p class="sub">{{ subText }}</p>
    </header>

    <div class="tabs" role="tablist">
      <button
        v-for="m in (['email', 'phone'] as Mode[])"
        :key="m"
        type="button"
        role="tab"
        :aria-selected="mode === m"
        class="tab"
        :class="{ on: mode === m }"
        @click="switchMode(m)"
      >
        {{ m === 'email' ? '邮箱' : '手机号' }}
      </button>
    </div>

    <div class="form">
      <label class="field">
        <span class="label">{{ label }}</span>
        <input
          v-if="mode === 'email'"
          v-model="account"
          type="email"
          inputmode="email"
          autocomplete="email"
          placeholder="you@example.com"
        />
        <input
          v-else
          v-model="account"
          type="tel"
          inputmode="numeric"
          autocomplete="tel"
          maxlength="11"
          placeholder="13800138000"
        />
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

      <p v-if="devHint" class="devhint">
        模拟短信通道：验证码 <b>{{ devHint }}</b>，已自动填入
      </p>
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

.tabs {
  display: inline-flex;
  margin-top: 24px;
  padding: 3px;
  gap: 2px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.7);
  border: 1px solid var(--xl-line);
}

.tab {
  border: 0;
  background: transparent;
  color: var(--xl-ink-2);
  font-family: inherit;
  font-size: 13px;
  padding: 7px 18px;
  border-radius: 999px;
  transition: background 0.15s ease, color 0.15s ease;
}

.tab.on {
  background: var(--xl-primary);
  color: #fff;
}

.form {
  margin-top: 22px;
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

.devhint {
  margin: 12px 0 0;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--xl-ink-3);
}

.devhint b {
  color: var(--xl-primary);
  letter-spacing: 0.08em;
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
