# 巷里 · 前端（xiangli-web）

移动端 H5 前端，配合 `xiangli` 后端（Spring Boot :8081）使用。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 框架 | Vue 3.5 + TypeScript |
| 构建 | Vite 5 |
| UI | Vant 4（移动端组件库） |
| 状态 | Pinia |
| 路由 | Vue Router 4（history 模式） |
| 请求 | axios（统一拦截 `Result` 与 401） |

## 本地启动

```bash
cd web
npm install
npm run dev          # http://localhost:5173
```

后端需先在 `xiangli` 模块下启动（默认 `http://127.0.0.1:8081`）：

```bash
cd ../xiangli
mvn spring-boot:run
```

开发期所有请求走 Vite 代理，不存在跨域问题：

- `/api/**` → `http://127.0.0.1:8081/**`（去掉 `/api` 前缀）
- `/imgs/**` → `http://127.0.0.1:8081/imgs/**`（后端把上传目录映射到了这个路径）

## 目录结构

```
web/
├── public/               # 原样拷贝到产物根目录
│   ├── icons/            # PWA 图标（scripts/gen-icons.mjs 生成）
│   ├── manifest.webmanifest
│   └── sw.js             # Service Worker（仅生产注册）
├── scripts/
│   └── gen-icons.mjs     # 零依赖生成品牌图标
├── deploy/
│   ├── nginx.conf        # 生产 Nginx 配置
│   ├── xiangli.service   # 后端 systemd 单元
│   └── README.md         # 部署步骤与自检清单
├── src/
│   ├── api/              # http 实例 + 接口封装 + TS 类型
│   ├── components/       # ShopCard / BlogCard / EmptyBlock / Avatar
│   ├── router/           # 8 个页面的路由与登录守卫
│   ├── stores/           # user（token / 当前用户）
│   ├── styles/           # 设计变量、全局样式、骨架屏
│   ├── utils/            # auth（token 存取）、format（图片/评分/距离/时间）
│   └── views/            # 页面
└── vite.config.ts        # 代理、预览代理与别名
```

## 体验细节

- **骨架屏**：首页、关注流、店铺详情、笔记详情、个人中心、他人主页首屏都有对应形状的占位，避免白屏和布局跳动（限速 3G 下实测可见）。
- **空态与错误态**：统一用 `EmptyBlock`，`variant="error"` 时带「重新加载」按钮，把网络失败和「确实没数据」区分开。
- **下拉刷新**：刷新期间保留旧内容（不闪空），完成后提示「已经是最新的了」/「刷新失败」。
- **图片降级**：封面/头像/分类图标加载失败自动退化成文字块，不会出现破图。
- **分页**：`van-list` 的 `@load` 前 `loading` 已被置 true，防重必须用独立的 `busy` 标志，否则会死锁卡在「加载中」。

## 页面与接口对应

| 路由 | 页面 | 主要接口 |
| --- | --- | --- |
| `/` | 首页：分类 + 店铺列表 + 附近 + 热门笔记 | `GET /shop-type/list`、`GET /shop/of/type`、`GET /shop/of/name`、`GET /blog/hot` |
| `/shop/:id` | 店铺详情：图片、评分、优惠券秒杀 | `GET /shop/{id}`、`GET /voucher/list/{shopId}`、`POST /voucher-order/seckill/{id}` |
| `/blog/:id` | 笔记详情：点赞、评论、回复 | `GET /blog/{id}`、`PUT /blog/like/{id}`、`GET /blog-comments/{blogId}`、`POST /blog-comments` |
| `/blog/edit` | 发布笔记：标题、正文、图片、关联店铺 | `POST /upload/blog`、`POST /blog`、`GET /shop/of/name` |
| `/feed` | 关注流（游标分页） | `GET /blog/of/follow` |
| `/user` | 个人中心：签到、我的笔记 | `GET /user/me`、`POST /user/sign`、`GET /user/sign/count`、`GET /user/info/{id}`、`GET /blog/of/me` |
| `/user/edit` | 编辑资料：头像、昵称、城市、简介 | `POST /upload/avatar`、`PUT /user/profile`、`GET /user/info/{id}` |
| `/user/:id` | 他人主页：关注、共同关注、笔记 | `GET /user/{id}`、`GET /user/info/{id}`、`GET /follow/or/not/{id}`、`PUT /follow/{id}/{isFollow}`、`GET /follow/common/{id}` |
| `/user/:id/follows` | 关注 / 粉丝列表（`?tab=fans`） | `GET /follow/list/{id}?type=followee\|fans&current=` |
| `/login` | 验证码登录（邮箱 / 手机号切换） | `POST /user/code?phone=`、`POST /user/login` |

## 几个和后端强相关的约定

1. **统一响应体**：`{ success, errorMsg, data, total }`。`success=false` 时拦截器直接 Toast 并 reject。
2. **登录态**：token 存 `localStorage.xiangli_token`，请求头字段是 `authorization`（小写，后端就是这么取的）。后端每次请求会自动续期，前端不需要刷新逻辑。
3. **401 不是 JSON**：`LoginIntercepter` 直接 `response.setStatus(401)` 返回空体，所以拦截器必须按状态码判断，不能读 `data.success`。
4. **登录参数在 query 上**：`POST /user/code?phone=账号`，字段名叫 `phone`，实际传邮箱或手机号都可以。邮箱走 SMTP 真实发信；手机号走模拟短信通道，后端会把验证码放在 `data` 里返回，前端自动填入并提示（生产环境关掉 `xiangli.sms.expose-code` 后 `data` 为空）。
5. **分页没有 total**：`/shop/**` 每页 5 条、`/blog/**` 每页 10 条，用「本页是否满页」判断到底。
6. **关注流是游标分页**：首次 `lastId = Date.now()`、`offset = 0`；下一页取返回的 `minTime` / `offset`；后端每页固定 2 条。
7. **图片路径**：后端返回 `/blogs/3/a/uuid.png` 或 `/types/ms.png`，前端统一拼成 `/imgs` + 路径；远程 URL（如大众点评图床）原样透传。
8. **数值格式**：`score` 是乘 10 的整数（45 → 4.5 分）；`distance` 只有带经纬度查询时才有，单位米。
9. **上传需要登录**：`/upload/blog` 与 `/upload/avatar` 都不再匿名开放，必须带 `authorization`，否则返回 401。
10. **头像与笔记图同一套路径规则**：`icon` 存的是 `/avatars/x/y/uuid.png`（或种子头像 `/imgs/icons/user1.jpg`），和笔记图一样交给 `imgUrl()` 拼 `/imgs` 前缀，不需要额外处理。
11. **关注 / 粉丝列表**：`GET /follow/list/{id}?type=followee|fans&current=`，每页 10 条、按关注时间倒序，同样没有 `total`。后端用 `listByIds` 取用户信息（不保证顺序），返回前已按关注时间重排并过滤掉已注销用户。

## 构建与部署

```bash
npm run build        # 产物在 dist/
npm run preview      # 本地起生产构建（含 PWA），已配好 /api 与 /imgs 代理
```

完整的服务器部署步骤（后端 systemd、Nginx、权限、自检命令）见 [`deploy/README.md`](./deploy/README.md)，配置文件在同目录：

- `deploy/nginx.conf`：history 回退、`/assets` 长缓存、`sw.js` 不缓存、`/api` 反代、`/imgs` 优先磁盘再回落后端
- `deploy/xiangli.service`：后端以 `www-data` 运行，工作目录必须是 `xiangli` 模块目录

## PWA

- `public/manifest.webmanifest`：standalone 显示、品牌色、3 个尺寸图标（含 maskable）
- `public/sw.js`：**接口一律走网络不缓存**，图片缓存优先，静态资源缓存优先，页面导航网络优先 + 离线回退首页
- 仅在 `import.meta.env.PROD` 下注册，开发期不会干扰热更新
- 图标由 `npm run icons` 生成（`scripts/gen-icons.mjs`，零依赖手写 PNG 编码，改品牌色后重跑即可）

> 发布新版本时，如果改了缓存策略，记得把 `sw.js` 顶部的 `VERSION` 加一。

## 静态资源

分类图标（`/types/*.png`）、笔记封面（`/imgs/blogs/**`）和种子用户头像（`/imgs/icons/*.jpg`）都随代码分发，放在后端 `xiangli/src/main/resources/static/imgs/`，通过 `/imgs/**` 暴露。后端 `MvcConfig` 为这个路径配了两个 location：

1. `xiangli.upload.dir`（运行时上传目录，优先）
2. `classpath:/static/imgs/`（随 jar 分发的种子资源，兜底）

所以新克隆的仓库不用手工补图就能正常显示；用户上传的图片仍然写在上传目录，不会被提交进 git。

| 资源 | 来源 | 许可 |
| --- | --- | --- |
| 分类图标 | [Iconify](https://iconify.design) 的 Material Design Icons 集（`mdi:*`） | Apache 2.0 |
| 笔记封面 | [Lorem Picsum](https://picsum.photos)（原图随旧 Nginx 目录丢失，用真实照片占位） | Unsplash License |
| 用户头像 | 同上，`/imgs/icons/user{1,2,5,1019}.jpg`，240×240 | Unsplash License |

图标渲染成品牌色 `#E4572E` 的 96×96 透明 PNG，前端按 26×26 显示。要换图形，改 `mdi` 图标名重新生成即可；要换品牌色，改 `--xl-primary` 后同步重渲染。
