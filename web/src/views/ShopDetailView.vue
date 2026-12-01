<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showDialog, showToast } from 'vant'
import { seckillApi, shopApi, voucherApi } from '@/api'
import type { Shop, Voucher } from '@/api/types'
import { countdownText, distanceText, imgUrl, moneyText, parseDate, scoreText, splitImages } from '@/utils/format'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const shopId = String(route.params.id)

const shop = ref<Shop | null>(null)
const vouchers = ref<Voucher[]>([])
const loading = ref(true)
const grabbing = ref<number | null>(null)
const now = ref(Date.now())
let timer: number | undefined

const images = computed(() => splitImages(shop.value?.images))

function cleanRules(rules?: string) {
  if (!rules) return ''
  // 数据库里存的是字面量 \n，直接显示会很怪
  return rules.replace(/\\n/g, ' · ').replace(/\s+/g, ' ').trim()
}

function voucherState(v: Voucher) {
  if (v.type !== 1) return { key: 'plain', label: '到店核销', disabled: true }
  const begin = parseDate(v.beginTime)
  const end = parseDate(v.endTime)
  if (end && now.value > end) return { key: 'end', label: '已结束', disabled: true }
  if (begin && now.value < begin) {
    const left = countdownText(v.beginTime)
    return { key: 'soon', label: left ? `未开始 ${left}` : '未开始', disabled: true }
  }
  if (typeof v.stock === 'number' && v.stock <= 0) return { key: 'sold', label: '已抢光', disabled: true }
  return { key: 'live', label: '立即抢', disabled: false }
}

async function grab(v: Voucher) {
  if (!store.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  grabbing.value = v.id
  try {
    await seckillApi.create(v.id)
    showDialog({
      title: '抢到了',
      message: '订单正在生成，稍后可在「我的」里查看。',
      confirmButtonText: '知道了',
      theme: 'round-button',
    })
  } catch {
    // 已提示
  } finally {
    grabbing.value = null
  }
}

onMounted(async () => {
  try {
    const [detail, vs] = await Promise.all([shopApi.detail(shopId), voucherApi.ofShop(shopId)])
    shop.value = detail.data ?? null
    vouchers.value = vs.data ?? []
  } catch {
    shop.value = null
  } finally {
    loading.value = false
  }
  timer = window.setInterval(() => (now.value = Date.now()), 1000)
})

onBeforeUnmount(() => window.clearInterval(timer))
</script>

<template>
  <div class="page page--flat detail">
    <div class="gallery">
      <van-swipe v-if="images.length" class="swipe" :autoplay="4000" indicator-color="#ffffff">
        <van-swipe-item v-for="(p, i) in images" :key="i">
          <img :src="imgUrl(p)" :alt="shop?.name" />
        </van-swipe-item>
      </van-swipe>
      <div v-else class="thumb-fallback gallery-empty">{{ (shop?.name || '店').slice(0, 1) }}</div>
      <button class="back" type="button" @click="router.back()">
        <van-icon name="arrow-left" size="18" />
      </button>
    </div>

    <template v-if="loading">
      <section class="section info">
        <div class="sk sk-line lg" style="width: 52%; height: 22px"></div>
        <div class="sk sk-line" style="width: 36%; margin-top: 14px"></div>
        <div class="sk sk-line" style="width: 64%; margin-top: 10px"></div>
      </section>
      <section class="section">
        <div class="sk sk-line" style="width: 24%; margin-bottom: 12px"></div>
        <div class="sk" style="height: 92px; border-radius: 14px"></div>
        <div class="sk" style="height: 92px; border-radius: 14px; margin-top: 10px"></div>
      </section>
      <section class="section">
        <div class="sk" style="height: 108px; border-radius: 14px"></div>
      </section>
    </template>

    <template v-else-if="shop">
      <section class="section info">
        <h1 class="name">{{ shop.name }}</h1>
        <div class="meta">
          <span class="score">{{ scoreText(shop.score) }}</span>
          <span class="tiny">分</span>
          <span class="dot">·</span>
          <span class="tiny">{{ shop.comments || 0 }} 条评价</span>
          <span class="dot">·</span>
          <span class="tiny">{{ shop.area }}</span>
        </div>
        <div class="tags">
          <span class="tag">{{ shop.avgPrice ? `人均 ¥${shop.avgPrice}` : '人均未知' }}</span>
          <span class="tag">已售 {{ shop.sold || 0 }}</span>
          <span v-if="shop.distance" class="tag">{{ distanceText(shop.distance) }}</span>
        </div>
      </section>

      <section v-if="vouchers.length" class="section">
        <div class="section-head">
          <h2 class="section-title">店内优惠</h2>
          <span class="section-more">{{ vouchers.length }} 张</span>
        </div>
        <div class="vouchers">
          <article v-for="v in vouchers" :key="v.id" class="voucher" :class="`voucher--${voucherState(v).key}`">
            <div class="v-left">
              <p class="v-pay">
                <span class="unit">¥</span>{{ moneyText(v.payValue) }}
              </p>
              <p class="v-off">抵 ¥{{ moneyText(v.actualValue) }}</p>
            </div>
            <div class="v-mid">
              <p class="v-title">{{ v.title }}</p>
              <p class="v-sub">{{ v.subTitle }}</p>
              <p class="v-rules">{{ cleanRules(v.rules) }}</p>
              <p v-if="v.beginTime" class="v-time">{{ v.beginTime.replace('T', ' ').slice(0, 16) }} 开抢</p>
            </div>
            <div class="v-right">
              <button
                class="v-btn"
                type="button"
                :disabled="voucherState(v).disabled || grabbing === v.id"
                @click="grab(v)"
              >
                {{ grabbing === v.id ? '抢购中' : voucherState(v).label }}
              </button>
              <span v-if="typeof v.stock === 'number'" class="v-stock">剩 {{ v.stock }} 张</span>
            </div>
          </article>
        </div>
      </section>

      <section class="section">
        <div class="section-head">
          <h2 class="section-title">到店信息</h2>
        </div>
        <div class="card cells">
          <div class="cell">
            <van-icon name="location-o" />
            <div>
              <p class="cell-main">{{ shop.address || '地址待补充' }}</p>
              <p class="cell-sub">{{ shop.area }}</p>
            </div>
          </div>
          <div class="cell">
            <van-icon name="clock-o" />
            <div>
              <p class="cell-main">{{ shop.openHours || '营业时间待补充' }}</p>
              <p class="cell-sub">建议提前电话确认</p>
            </div>
          </div>
        </div>
      </section>

      <div class="bottom">
        <button class="ghost" type="button" @click="router.push('/')">继续逛</button>
        <button class="primary" type="button" @click="router.push('/blog/edit')">写探店笔记</button>
      </div>
    </template>

    <div v-else class="section">
      <div class="card empty">
        <p>这家店没找到</p>
        <span>可能已经下架，回首页看看别家</span>
        <van-button size="small" round type="primary" @click="router.replace('/')">回首页</van-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.detail {
  padding-bottom: calc(88px + env(safe-area-inset-bottom));
  background: var(--xl-bg);
}

.gallery {
  position: relative;
  height: 250px;
  background: #efe8e1;
}

.swipe,
.swipe :deep(.van-swipe-item) {
  height: 250px;
}

.swipe img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.gallery-empty {
  height: 100%;
  font-size: 48px;
}

.back {
  position: absolute;
  top: 14px;
  left: 14px;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  border: 0;
  background: rgba(28, 24, 21, 0.42);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  backdrop-filter: blur(4px);
}

.info {
  margin-top: -18px;
  position: relative;
  background: var(--xl-bg);
  border-radius: 18px 18px 0 0;
  padding-top: 18px;
}

.name {
  margin: 0;
  font-family: 'Songti SC', 'Noto Serif SC', serif;
  font-size: 21px;
  font-weight: 500;
  line-height: 1.35;
}

.meta {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin-top: 8px;
  font-size: 12px;
}

.meta .score {
  font-size: 17px;
}

.dot {
  color: var(--xl-ink-3);
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.tag {
  font-size: 11px;
  color: var(--xl-ink-2);
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 999px;
  padding: 3px 9px;
}

.vouchers {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.voucher {
  display: flex;
  align-items: stretch;
  background: #fff;
  border: 1px solid var(--xl-line);
  border-radius: 14px;
  overflow: hidden;
}

.v-left {
  flex: 0 0 92px;
  padding: 14px 10px;
  background: var(--xl-primary-soft);
  color: var(--xl-primary);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  border-right: 1px dashed #f0c9b9;
}

.voucher--end .v-left,
.voucher--sold .v-left,
.voucher--plain .v-left {
  background: #f3efea;
  color: var(--xl-ink-2);
  border-right-color: #e3dcd4;
}

.v-pay {
  margin: 0;
  font-size: 24px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  line-height: 1.1;
}

.v-pay .unit {
  font-size: 13px;
  margin-right: 1px;
}

.v-off {
  margin: 4px 0 0;
  font-size: 11px;
  opacity: 0.85;
}

.v-mid {
  flex: 1;
  min-width: 0;
  padding: 12px;
}

.v-title {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.v-sub,
.v-rules {
  margin: 3px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.v-time {
  margin: 5px 0 0;
  font-size: 11px;
  color: var(--xl-primary);
}

.v-right {
  flex: 0 0 86px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding-right: 10px;
}

.v-btn {
  border: 0;
  border-radius: 999px;
  padding: 7px 12px;
  font-size: 12px;
  background: var(--xl-primary);
  color: #fff;
  font-family: inherit;
  white-space: nowrap;
}

.v-btn:disabled {
  background: #e8e2db;
  color: #a9a19a;
}

.voucher--soon .v-btn:disabled {
  background: #fdf1e6;
  color: #b07d1a;
}

.v-stock {
  font-size: 10.5px;
  color: var(--xl-ink-3);
}

.cells {
  padding: 4px 14px;
}

.cell {
  display: flex;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px solid var(--xl-line);
  color: var(--xl-ink-2);
  font-size: 14px;
}

.cell:last-child {
  border-bottom: 0;
}

.cell-main {
  margin: 0;
  font-size: 13px;
  color: var(--xl-ink);
  line-height: 1.5;
}

.cell-sub {
  margin: 3px 0 0;
  font-size: 11.5px;
  color: var(--xl-ink-3);
}

.bottom {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: 480px;
  display: flex;
  gap: 10px;
  padding: 10px 16px calc(10px + env(safe-area-inset-bottom));
  background: rgba(255, 255, 255, 0.97);
  border-top: 1px solid var(--xl-line);
  box-sizing: border-box;
}

.ghost,
.primary {
  flex: 1;
  height: 44px;
  border-radius: 999px;
  font-size: 14px;
  font-family: inherit;
}

.ghost {
  border: 1px solid var(--xl-line);
  background: #fff;
  color: var(--xl-ink-2);
}

.primary {
  border: 0;
  background: var(--xl-primary);
  color: #fff;
  font-weight: 500;
}

.empty {
  padding: 32px 20px;
  text-align: center;
}

.empty p {
  margin: 0;
  font-size: 15px;
}

.empty span {
  display: block;
  margin: 6px 0 16px;
  font-size: 12px;
  color: var(--xl-ink-3);
}
</style>
