# 巷里（Xiangli）

面向本地生活场景的探店与优惠服务平台，**前后端完整实现**。后端提供商铺浏览、内容社区、优惠券秒杀等能力，前端是 Vue 3 + Vant 4 的移动端 H5。项目针对缓存一致性、高并发秒杀、登录安全等工程问题做了系统性设计。

- 前端：`web/` — Vue 3 + Vite + Vant 4 移动端 H5
- 后端：`xiangli/` — Spring Boot + MyBatis-Plus + Redis + RabbitMQ
- 仓库：<https://github.com/unknownman-li/Xiangli_front>

## 功能特性

**移动端 H5（`web/`）**
- 10 个页面覆盖全部接口：首页、店铺详情、笔记详情、发布笔记、关注流、个人中心、编辑资料、他人主页、关注/粉丝列表、登录
- 骨架屏、空态与错误态、下拉刷新、图片加载失败降级，弱网下不白屏、不破图
- PWA：可添加到主屏幕，静态资源离线可用；接口一律不缓存，保证秒杀与登录态实时

**商户**
- 商铺查询与分类浏览，缓存穿透（空值缓存）/ 击穿（互斥锁、逻辑过期两种方案）/ 雪崩防护，统一封装在 `CacheClient`
- 店铺类型缓存（Redis ZSet，按排序字段存储）

**优惠券秒杀**
- Redis Lua 脚本原子校验库存 + 一人一单（Set 去重）
- RabbitMQ 异步下单：`seckillExchange` 主题交换机 → `seckillQueue`，消费者事务落库、CAS 扣减库存，保证不超卖
- Guava `RateLimiter` 令牌桶限流（10 QPS），超出返回"目前网络正忙，请重试"

**用户**
- 双通道验证码登录：**邮箱**走 SMTP 真实发信，**手机号**走短信通道（未接真实网关，当前为模拟通道，验证码打印到日志）
- 两种账号共用同一套滑动窗口限流：1 分钟 1 次 / 5 分钟 5 次 / 一级封禁 5 分钟 / 二级封禁 20 分钟
- 验证码 2 分钟有效，登录成功后立即删除
- 个人资料编辑：头像上传、昵称、城市、简介；改完同步刷新 Redis 登录态，无需重新登录
- Redis Hash 登录态 + 双拦截器（登录校验 / 刷新 token 有效期）
- 签到（BitMap）、连续签到统计、UV 统计（HyperLogLog）

**内容社区**
- 探店内容发布，点赞（ZSet Top 排行），滚动分页信息流（关注 / 热门）
- 好友关注、共同关注、关注流；关注 / 粉丝数实时统计，点数字即可展开关注列表与粉丝列表
- 评论与回复

**附近与上传**
- 附近商铺查询（GEO 实现，注意：`GEOSEARCH` 需要 Redis 6.2+）
- 图片上传（后缀白名单 + 防目录穿越）

## 技术架构

```
浏览器（Vue 3 + Vant 4 H5）
        │
        ├── 开发期：Vite :5173（/api、/imgs 代理到 8081）
        │
        ▼
Nginx（静态资源 + /api 反代 + /imgs 图片）
        │
        ▼
Spring Boot :8081 ───► MySQL（业务数据）
   │      │
   │      └───► Redis（缓存 / 登录态 / 计数 / GEO）
   │
   └───► RabbitMQ（秒杀异步下单）
```

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 后端框架 | Spring Boot 2.3.12、Spring MVC、MyBatis-Plus 3.4.3 |
| 后端语言 / 构建 | Java 8、Maven |
| 前端框架 | Vue 3.5、TypeScript |
| 前端构建 | Vite 5 |
| 前端 UI / 状态 / 路由 | Vant 4、Pinia、Vue Router 4（history 模式） |
| 数据存储 | MySQL、Redis（Lettuce 连接池） |
| 消息队列 | RabbitMQ（TopicExchange 异步秒杀） |
| 限流 | Guava RateLimiter（令牌桶）、Redis ZSet（滑动窗口） |
| 其他 | Redisson、Hutool、javax.mail（SMTP）、axios |

## 关键技术设计

**缓存体系**：三套方案按数据特征选型——空值缓存解决穿透；互斥锁与逻辑过期分别解决击穿（强一致 vs 高可用）；TTL 随机化避免雪崩。统一由 `CacheClient` 提供，业务侧只传 key 前缀、ID、类型和失效策略。

**秒杀链路**：Guava 令牌桶挡在入口削峰 → Lua 脚本原子完成"库存校验 + 一人一单 + 减库存" → 发送 MQ 消息立即返回订单号（响应约 26ms）→ 消费者在事务内二次校验一人一单、CAS 扣减数据库库存后落库。同步链路只做资格判定，真正的写入异步化，避免超卖。

**登录与安全**：邮箱验证码 + 滑动窗口限流（Redis ZSet 记录发送时间戳），叠加一级（5 分钟）/ 二级（20 分钟）封禁；登录态存 Redis Hash，双拦截器分离"登录校验"和"token 续期"职责；验证码用后即删。

**信息流**：关注流采用推模式写入粉丝收件箱（ZSet 按时间戳排序），按 score 滚动分页，避免深度分页问题。

**统计**：签到用 BitMap 按用户-月份存储，连续签到通过位运算回溯；UV 用 HyperLogLog 去重统计，内存占用恒定。

**前端数据一致性**：axios 统一拦截响应体与 401；后端 401 返回空体，因此按 HTTP 状态码判断而非读 `success` 字段；分页无 `total`，用"本页是否满页"判断到底。

## 环境要求

| 组件 | 版本 |
| --- | --- |
| JDK | 8 |
| Maven | 3.6+ |
| Node.js | 18+（Vite 5 要求） |
| MySQL | 5.7+（本项目在 MySQL 9.x 实测） |
| Redis | 5.0+（**附近商铺接口需 6.2+**，5.x 不支持 `GEOSEARCH`） |
| RabbitMQ | 3.8+ |

RabbitMQ 可用 Docker 快速启动（创建管理员账号 `xiangli / 123456`）：

```bash
docker run -d --name rabbitmq \
  -p 5672:5672 -p 15672:15672 \
  -e RABBITMQ_DEFAULT_USER=xiangli \
  -e RABBITMQ_DEFAULT_PASS=123456 \
  rabbitmq:3.9-management
```

## 快速开始

### 1. 初始化数据库

SQL 脚本不包含建库语句，需要先建库再导入：

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS xiangli DEFAULT CHARSET utf8mb4"
mysql -uroot -p xiangli < xiangli/src/main/resources/db/xiangli.sql
```

### 2. 启动中间件

确保本机 Redis（默认 `127.0.0.1:6379`）、RabbitMQ（默认 `127.0.0.1:5672`）和 MySQL（默认 `127.0.0.1:3306`）已启动。

### 3. 配置

- 数据库 / Redis / RabbitMQ 连接信息在 `xiangli/src/main/resources/application.yaml`，默认值均为本机地址，按需修改。
- **邮箱验证码需要 SMTP 凭据**：仓库内的 `application.yaml` 只保留空的占位符，实际账号请写入**外部配置文件** `xiangli/config/application.yaml`（已被 `.gitignore` 忽略，不会提交）：

```yaml
xiangli:
  mail:
    username: your-qq@qq.com        # QQ 邮箱
    password: your-smtp-auth-code   # QQ 邮箱 SMTP 授权码（非登录密码）
```

获取授权码：QQ 邮箱 → 设置 → 账户 → 开启 POP3/SMTP 服务 → 生成授权码。

> 注意：外部配置按工作目录查找，因此需要在 `xiangli` 模块目录下启动应用，否则读不到邮箱配置。

### 4. 启动后端

```bash
cd xiangli
mvn spring-boot:run
```

服务地址：`http://localhost:8081`

### 5. 启动前端

```bash
cd web
npm install
npm run dev          # http://localhost:5173
```

开发期由 Vite 代理转发（`/api/**` → `8081/**`，`/imgs/**` → `8081/imgs/**`），无需处理跨域。

### 6. 生产构建与部署

```bash
cd web
npm run build        # 产物在 web/dist
npm run preview      # 本地起生产构建（含 PWA），已配好代理
```

构建产物交给 Nginx 托管，完整的服务器部署步骤（后端 systemd、Nginx、权限、自检命令）见 [`web/deploy/README.md`](web/deploy/README.md)。

图片上传目录由配置项 `xiangli.upload.dir` 指定（默认 `./upload/imgs`，相对于 `xiangli` 模块目录），后端通过 `/imgs/**` 对外暴露，不再依赖 Nginx 目录结构。

## 页面一览

| 路由 | 页面 | 主要接口 |
| --- | --- | --- |
| `/` | 首页：分类 + 店铺列表 + 附近 + 热门笔记 | `GET /shop-type/list`、`GET /shop/of/type`、`GET /shop/of/name`、`GET /blog/hot` |
| `/shop/:id` | 店铺详情：图片、评分、优惠券秒杀 | `GET /shop/{id}`、`GET /voucher/list/{shopId}`、`POST /voucher-order/seckill/{id}` |
| `/blog/:id` | 笔记详情：点赞、评论、回复 | `GET /blog/{id}`、`PUT /blog/like/{id}`、`GET /blog-comments/{blogId}`、`POST /blog-comments` |
| `/blog/edit` | 发布笔记 | `POST /upload/blog`、`POST /blog` |
| `/feed` | 关注流（游标分页） | `GET /blog/of/follow` |
| `/user` | 个人中心：签到、我的笔记 | `GET /user/me`、`POST /user/sign`、`GET /user/sign/count`、`GET /user/info/{id}`、`GET /blog/of/me` |
| `/user/edit` | 编辑资料：头像、昵称、城市、简介 | `PUT /user/profile`、`POST /upload/avatar` |
| `/user/:id` | 他人主页：关注、共同关注、笔记 | `GET /user/{id}`、`GET /user/info/{id}`、`GET /follow/or/not/{id}`、`PUT /follow/{id}/{isFollow}`、`GET /follow/common/{id}` |
| `/user/:id/follows` | 关注 / 粉丝列表（`?tab=fans`） | `GET /follow/list/{id}?type=followee\|fans` |
| `/login` | 邮箱 / 手机号验证码登录 | `POST /user/code?phone=`、`POST /user/login` |

前端与后端强相关的约定（响应体、token 头、401 空体、分页规则、图片路径、数值单位）整理在 [`web/README.md`](web/README.md)。

## 主要接口

| 模块 | 接口 | 说明 |
| --- | --- | --- |
| 用户 | `POST /user/code` | 发送验证码（参数名 `phone`，兼容邮箱与手机号） |
| | `POST /user/login` | 验证码登录，返回 token |
| | `POST /user/logout` | 退出登录（删除 Redis 登录态） |
| | `GET /user/me` | 当前登录用户 |
| | `PUT /user/profile` | 编辑资料（昵称 / 头像 / 城市 / 简介） |
| | `GET /user/info/{id}` | 主页统计：关注 / 粉丝 / 笔记数 / 获赞数（按 `tb_follow`、`tb_blog` 实时算） |
| | `POST /user/sign` / `GET /user/sign/count` | 签到 / 连续签到天数 |
| | `GET /user/uv` | 当日 UV 统计（接口保留，前端已不再展示） |
| 商铺 | `GET /shop/{id}`、`GET /shop/of/type`、`GET /shop/of/name` | 商铺查询（缓存） |
| | `GET /shop-type/list` | 店铺类型列表（ZSet 缓存） |
| 秒杀 | `POST /voucher-order/seckill/{id}` | 秒杀下单（令牌桶 + Lua + MQ） |
| 内容 | `POST /blog`、`GET /blog/{id}`、`PUT /blog/like/{id}` | 发布 / 详情 / 点赞 |
| | `GET /blog/of/follow`、`GET /blog/hot` | 关注流 / 热门 |
| 评论 | `POST /blog-comments`、`GET /blog-comments/{blogId}` | 发表评论（支持回复） |
| 关注 | `PUT /follow/{id}/{isFollow}`、`GET /follow/common/{id}` | 关注 / 共同关注 |
| | `GET /follow/list/{id}?type=followee\|fans&current=` | 关注列表 / 粉丝列表（按关注时间倒序，需登录） |
| 上传 | `POST /upload/blog` | 笔记配图上传（返回 `/blogs/x/y/uuid.png`） |
| | `POST /upload/avatar` | 头像上传（返回 `/avatars/x/y/uuid.png`），需登录 |
| 静态 | `GET /imgs/**` | 图片直出：先查上传目录，回落 `classpath:/static/imgs/` 种子资源 |

## 项目结构

```
Xiangli_front/
├── web/                          # 前端（Vue 3 + Vite + Vant 4）
│   ├── public/                   # manifest、Service Worker、PWA 图标
│   ├── scripts/gen-icons.mjs     # 零依赖生成品牌图标
│   ├── deploy/                   # Nginx 配置、systemd 单元、部署说明
│   └── src/{api,components,router,stores,styles,utils,views}
└── xiangli/                      # 后端（Spring Boot）
    ├── config/                   # 本地私有配置（gitignored，含 SMTP 凭据）
    ├── upload/imgs/              # 图片上传目录（gitignored）
    └── src/main/
        ├── java/com/xiangli/
        │   ├── config/           # MVC（拦截器 / CORS / 静态资源）、MyBatis-Plus、Redis、RabbitMQ
        │   ├── controller/       # 接口层
        │   ├── service/impl/     # 业务实现（缓存、秒杀、登录、社交）
        │   ├── mq/               # MQ 生产者 / 消费者
        │   ├── utils/            # CacheClient、RedisIdWorker、MailUtils 等
        │   └── entity/dto/mapper/
        └── resources/
            ├── application.yaml  # 主配置（SMTP 留空、上传目录）
            ├── seckill.lua       # 秒杀原子脚本
            └── db/xiangli.sql    # 建表与初始化数据
```

## 秒杀链路实测

链路为「令牌桶限流 → Lua 原子扣库存 → MQ 异步落库」，三道防线分别在 Redis、MQ 消费者和数据库侧。以下场景均已在本机实测通过：

| 场景 | 结果 |
| --- | --- |
| 正常抢券 | Redis 库存 99→98、MQ 收发各 1 条、DB 库存 98、订单落库 |
| 同一用户重复抢 | `不能重复下单`（Lua 返回 2） |
| 未登录 | HTTP 401 |
| 已过期券 | `秒杀已经结束！` |
| Redis 库存为 0 | `库存不足`（Lua 返回 1），库存未被误扣 |
| 投递重复用户消息 | 消费者打 `该用户已购买过`，不产生订单 |
| 投递库存为 0 的消息 | CAS `Updates: 0` → `库存不足`，不产生订单 |
| 20 用户并发 | 20/20 成功，Redis 与 DB 库存同步 98→78，新增 20 单，队列排空 |
| 库存 3 / 并发 10 | 恰好 3 单成功、7 单拒绝，库存归零，无负库存 |

后两道防线（消费者内的一人一单校验、`stock > 0` 的 CAS 乐观锁）是关键：即使 Redis 与数据库不一致（Redis 被清空、订单集合丢失），也不会重复下单或超卖。

## 路线图

- [x] 后端核心功能与性能优化（缓存体系 / 秒杀 / 限流 / 异步下单）
- [x] 前端界面重构（Vue 3 + Vant 4，10 个页面覆盖全部接口）
- [x] PWA 与部署配置（Service Worker、Nginx、systemd）
- [ ] 服务器实际部署上线

## 说明

- 附近商铺等 GEO 接口需要 Redis 6.2+，低版本会因不支持 `GEOSEARCH` 而不可用。
- `tb_user.phone` 为 `varchar(100)`，账号兼容邮箱与手机号两种形式。
- 手机号登录未接入真实短信网关：验证码只打印到后端日志，并在 `xiangli.sms.expose-code=true` 时随接口响应返回，方便本地自测。**生产环境必须置为 `false`**，否则知道手机号就能直接登录。接入真实网关只需替换 `SmsSender.send()` 的实现。
- 关注数与粉丝数由 `GET /user/info/{id}` 按 `tb_follow` 实时统计，笔记数与获赞数按 `tb_blog` 聚合。`tb_user_info` 里的 `fans` / `followee` 是历史遗留的冗余列，已不参与计算，避免计数漂移。
- 关注 / 粉丝列表由 `GET /follow/list/{id}` 分页返回，按关注时间倒序；`listByIds` 不保证顺序，服务层会按关注时间重排并过滤已注销用户。
- 单条笔记详情 `/blog/{id}` 允许游客浏览，`/blog/of/**`、`/blog/likes/**` 仍需登录。
- 本仓库不包含任何邮箱授权码 / 密码凭据，请勿将凭据提交到公开仓库。
- 分类图标与笔记封面随代码分发，放在 `xiangli/src/main/resources/static/imgs/`，后端 `/imgs/**` 会先找上传目录、找不到再回落到 classpath，因此新克隆的仓库不用手工补图。来源与许可见 [`web/README.md`](web/README.md)。

## 常见问题

**邮件发送报 `PKIX path building failed`（JDK 8 证书库过旧）**

低版本 JDK 8（如 8u05）自带的 cacerts 缺少部分现代根证书，访问 SMTP 时 TLS 校验失败。解决方案：用较新 JDK 的证书库生成 JKS 信任库，启动时指定：

```bash
keytool -importkeystore -srckeystore "<新JDK>/lib/security/cacerts" -srcstorepass changeit \
  -destkeystore config/cacerts.jks -deststoretype JKS -deststorepass changeit -noprompt

java -Djavax.net.ssl.trustStore=config/cacerts.jks -jar target/xiangli-0.0.1-SNAPSHOT.jar
```

或将 JDK 升级到 8u301+ 等较新的 8 系版本，其证书库已包含所需根证书。

**秒杀接口报 `attempt to compare nil with number`**

Redis 重启或被清空后 `seckill:stock:{id}` 会丢失，Lua 里 `tonumber(nil)` 直接抛错。现已在下单前检测 key 是否存在，缺失时按数据库库存回填并打印告警日志，无需手工干预。

**前端首屏空白 / 列表卡在"加载中"**

`van-list` 在触发 `@load` 前已把 `loading` 置为 `true`，处理函数里若用 `loading` 做防重会死锁。本项目改用独立的 `busy` 标志，并在首屏数据就绪后手动调用 `check()` 补页。
