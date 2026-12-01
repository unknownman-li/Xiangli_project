const IMG_BASE = import.meta.env.VITE_IMG_BASE ?? ''

/** 后端图片路径有两种形态：/blogs/3/a/uuid.png（上传返回）和 /imgs/blogs/x.jpg（历史数据），统一成可访问地址 */
export function imgUrl(path?: string | null): string {
  if (!path) return ''
  if (/^(https?:)?\/\//.test(path)) return path
  const p = path.startsWith('/') ? path : `/${path}`
  // 历史数据里已经带了 /imgs 前缀，不要重复拼
  if (p.startsWith('/imgs/')) return `${IMG_BASE}${p}`
  return `${IMG_BASE}/imgs${p}`
}

export function splitImages(images?: string | null): string[] {
  if (!images) return []
  return images
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
}

/** 后端评分是 1~5 分乘 10 保存，如 45 => 4.5 */
export function scoreText(score?: number | null): string {
  if (score === null || score === undefined) return '暂无评分'
  return (score / 10).toFixed(1)
}

export function priceText(avgPrice?: number | null): string {
  if (!avgPrice) return '人均未知'
  return `¥${avgPrice}/人`
}

/** 距离单位是米，只有带经纬度查询时才有值 */
export function distanceText(distance?: number | null): string {
  if (distance === null || distance === undefined) return ''
  if (distance < 1000) return `${Math.round(distance)}m`
  return `${(distance / 1000).toFixed(1)}km`
}

/** 券的 pay_value / actual_value 在数据库里是「分」，展示要转成元，如 4750 => 47.5 */
export function moneyText(fen?: number | null): string {
  if (fen === null || fen === undefined) return '0'
  const yuan = fen / 100
  return Number.isInteger(yuan) ? String(yuan) : yuan.toFixed(2).replace(/0$/, '')
}

function toDate(v?: string | null): Date | null {
  if (!v) return null
  const d = new Date(v.replace(' ', 'T'))
  return Number.isNaN(d.getTime()) ? null : d
}

/** 笔记正文里带 <br/> 这类标签，转成纯文本再渲染，避免标签裸露 */
export function plainText(html?: string | null): string {
  if (!html) return ''
  return html
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/(p|div)>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .trim()
}

export function timeAgo(v?: string | null): string {
  const d = toDate(v)
  if (!d) return ''
  const diff = Date.now() - d.getTime()
  if (diff < 60_000) return '刚刚'
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`
  if (diff < 30 * 86_400_000) return `${Math.floor(diff / 86_400_000)} 天前`
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

export function countdownText(target?: string | null): string {
  const d = toDate(target)
  if (!d) return ''
  const diff = d.getTime() - Date.now()
  if (diff <= 0) return ''
  const h = Math.floor(diff / 3_600_000)
  const m = Math.floor((diff % 3_600_000) / 60_000)
  const s = Math.floor((diff % 60_000) / 1000)
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  return `${m}:${String(s).padStart(2, '0')}`
}

export function parseDate(v?: string | null): number {
  const d = toDate(v)
  return d ? d.getTime() : 0
}
