import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { userApi } from '@/api'
import type { UserDTO } from '@/api/types'
import { getToken, removeToken, saveToken } from '@/utils/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(getToken())
  const profile = ref<UserDTO | null>(null)

  const isLogin = computed(() => Boolean(token.value))
  const displayName = computed(() => profile.value?.nickName || '巷里访客')

  async function fetchMe(force = false) {
    if (!token.value) {
      profile.value = null
      return null
    }
    if (profile.value && !force) return profile.value
    try {
      const res = await userApi.me()
      profile.value = res.data ?? null
    } catch {
      profile.value = null
    }
    return profile.value
  }

  async function login(account: string, code: string) {
    const res = await userApi.login(account, code)
    token.value = res.data
    saveToken(res.data)
    await fetchMe(true)
  }

  async function logout() {
    try {
      if (token.value) await userApi.logout()
    } catch {
      // 退出失败也要清本地状态
    }
    token.value = ''
    profile.value = null
    removeToken()
  }

  return { token, profile, isLogin, displayName, fetchMe, login, logout }
})
