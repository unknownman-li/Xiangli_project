// 生成 PWA 图标（无第三方依赖）：品牌色底 + 白色店铺门脸
// 用法：node scripts/gen-icons.mjs
import { deflateSync } from 'node:zlib'
import { writeFileSync, mkdirSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const OUT_DIR = resolve(dirname(fileURLToPath(import.meta.url)), '../public/icons')

const BRAND = [228, 87, 46]
const WHITE = [255, 255, 255]

const crcTable = (() => {
  const t = new Int32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    t[n] = c
  }
  return t
})()

function crc32(buf) {
  let c = 0xffffffff
  for (let i = 0; i < buf.length; i++) c = crcTable[(c ^ buf[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

function chunk(type, data) {
  const len = Buffer.alloc(4)
  len.writeUInt32BE(data.length, 0)
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data])
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(body), 0)
  return Buffer.concat([len, body, crc])
}

function encodePNG(size, rgba) {
  const stride = size * 4 + 1
  const raw = Buffer.alloc(stride * size)
  for (let y = 0; y < size; y++) {
    raw[y * stride] = 0
    rgba.copy(raw, y * stride + 1, y * size * 4, (y + 1) * size * 4)
  }
  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(size, 0)
  ihdr.writeUInt32BE(size, 4)
  ihdr[8] = 8
  ihdr[9] = 6
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', ihdr),
    chunk('IDAT', deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ])
}

// 归一化坐标下判断点是否落在圆角矩形内
function inRoundRect(x, y, x0, y0, x1, y1, r) {
  if (x < x0 || x > x1 || y < y0 || y > y1) return false
  const nearLeft = x < x0 + r
  const nearRight = x > x1 - r
  const nearTop = y < y0 + r
  const nearBottom = y > y1 - r
  if ((nearLeft || nearRight) && (nearTop || nearBottom)) {
    const cx = nearLeft ? x0 + r : x1 - r
    const cy = nearTop ? y0 + r : y1 - r
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r
  }
  return true
}

// 顶部为拱形的门：上方半圆 + 下方矩形
function inArch(x, y, x0, y0, x1, y1, r) {
  if (x < x0 || x > x1 || y > y1) return false
  const cx = (x0 + x1) / 2
  const cy = y0 + r
  if (y < cy) return (x - cx) ** 2 + (y - cy) ** 2 <= r * r
  return true
}

function render(size, glyphScale) {
  const px = Buffer.alloc(size * size * 4)
  const SS = 4
  const g = glyphScale
  const off = (1 - g) / 2

  // 归一化图形（乘以 g 后整体居中）
  const sign = [0.20, 0.27, 0.80, 0.325]
  const door = [0.34, 0.42, 0.66, 0.77]

  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      let whiteHits = 0
      for (let sy = 0; sy < SS; sy++) {
        for (let sx = 0; sx < SS; sx++) {
          const nx = (x + (sx + 0.5) / SS) / size
          const ny = (y + (sy + 0.5) / SS) / size
          const gx = (nx - off) / g
          const gy = (ny - off) / g
          const hit =
            inRoundRect(gx, gy, sign[0], sign[1], sign[2], sign[3], 0.018) ||
            inArch(gx, gy, door[0], door[1], door[2], door[3], 0.16)
          if (hit) whiteHits++
        }
      }
      const alpha = whiteHits / (SS * SS)
      const i = (y * size + x) * 4
      px[i] = Math.round(BRAND[0] + (WHITE[0] - BRAND[0]) * alpha)
      px[i + 1] = Math.round(BRAND[1] + (WHITE[1] - BRAND[1]) * alpha)
      px[i + 2] = Math.round(BRAND[2] + (WHITE[2] - BRAND[2]) * alpha)
      px[i + 3] = 255
    }
  }
  return encodePNG(size, px)
}

mkdirSync(OUT_DIR, { recursive: true })
const targets = [
  ['icon-192.png', 192, 1],
  ['icon-512.png', 512, 1],
  ['icon-maskable-512.png', 512, 0.72],
  ['apple-touch-icon.png', 180, 1],
]

for (const [name, size, scale] of targets) {
  const buf = render(size, scale)
  writeFileSync(resolve(OUT_DIR, name), buf)
  console.log(`${name}  ${size}x${size}  ${(buf.length / 1024).toFixed(1)} kB`)
}
