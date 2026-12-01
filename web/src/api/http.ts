import axios from 'axios'
import { showToast } from 'vant'
import router from '@/router'
import { getToken, removeToken } from '@/utils/auth'
import type { Result } from './types'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000,
})

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.authorization = token
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data as Result
    // 后端统一返回 { success, errorMsg, data, total }
    if (body && typeof body === 'object' && body.success === false) {
      const msg = body.errorMsg || '操作失败'
      showToast(msg)
      return Promise.reject(new Error(msg))
    }
    return body as unknown as never
  },
  (error) => {
    const status = error?.response?.status
    // 登录拦截器直接返回 401 且响应体为空，必须按状态码处理
    if (status === 401) {
      removeToken()
      const current = router.currentRoute.value
      showToast('登录已失效，请重新登录')
      if (current.path !== '/login') {
        router.replace({ path: '/login', query: { redirect: current.fullPath } })
      }
      return Promise.reject(error)
    }
    const msg = status ? `服务异常（${status}）` : '网络连接失败，请确认后端已启动'
    showToast(msg)
    return Promise.reject(error)
  }
)

export default http
