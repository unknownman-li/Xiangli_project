import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '@/utils/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: () => import('@/views/HomeView.vue'), meta: { tabbar: true } },
    {
      path: '/feed',
      name: 'feed',
      component: () => import('@/views/FeedView.vue'),
      meta: { tabbar: true, requireAuth: true },
    },
    {
      path: '/user',
      name: 'user',
      component: () => import('@/views/UserCenterView.vue'),
      meta: { tabbar: true },
    },
    // 必须放在 /user/:id 之前：静态段优先级更高，但显式靠前更直观
    {
      path: '/user/edit',
      name: 'profile-edit',
      component: () => import('@/views/ProfileEditView.vue'),
      meta: { requireAuth: true },
    },
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue') },
    { path: '/shop/:id', name: 'shop', component: () => import('@/views/ShopDetailView.vue') },
    {
      path: '/blog/edit',
      name: 'blog-edit',
      component: () => import('@/views/BlogEditView.vue'),
      meta: { requireAuth: true },
    },
    { path: '/blog/:id', name: 'blog', component: () => import('@/views/BlogDetailView.vue') },
    {
      path: '/user/:id/follows',
      name: 'follow-list',
      component: () => import('@/views/FollowListView.vue'),
      meta: { requireAuth: true },
    },
    { path: '/user/:id', name: 'profile', component: () => import('@/views/UserProfileView.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach((to) => {
  if (to.meta.requireAuth && !getToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
