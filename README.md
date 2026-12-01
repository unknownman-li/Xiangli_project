# 巷里（Xiangli）

巷里是一个面向本地生活场景的探店与优惠服务平台（后端）。围绕「发现身边的好店」这一核心场景，提供商铺信息与分类浏览、探店内容与评论互动、好友关系与信息流、优惠券秒杀等能力，并针对高并发、缓存一致性、登录安全等工程问题做了系统性设计。

## 功能特性

**商户**
- 商铺查询与分类浏览，缓存穿透（空值缓存）/ 击穿（互斥锁、逻辑过期两种方案）/ 雪崩防护，统一封装在 `CacheClient`
- 店铺类型缓存（Redis ZSet，按排序字段存储）

**优惠券秒杀**
- Redis Lua 脚本原子校验库存 + 一人一单（Set 去重）
- RabbitMQ 异步下单：`seckillExchange` 主题交换机 → `seckillQueue`，消费者事务落库、CAS 扣减库存，保证不超卖
- Guava `RateLimiter` 令牌桶限流（10 QPS），超出返回"目前网络正忙，请重试"

**用户**
- 邮箱验证码登录：SMTP 发送 5 位验证码，2 分钟有效，登录成功后删除
- 验证码发送滑动窗口限流：1 分钟 1 次 / 5 分钟 5 次 / 一级封禁 5 分钟 / 二级封禁 20 分钟
- Redis Hash 登录态 + 双拦截器（登录校验 / 刷新 token 有效期）
- 签到（BitMap）、连续签到统计、UV 统计（HyperLogLog）

**内容社区**
- 探店内容发布，点赞（ZSet Top 排行），滚动分页信息流（关注 / 热门）
- 好友关注、共同关注、关注流
- 评论与回复

**附近与上传**
- 附近商铺查询（GEO 实现，注意：`GEOSEARCH` 需要 Redis 6.2+）
- 图片上传

## 技术架构

```
浏览器（Vue 3 H5）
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

## 关键技术设计

**缓存体系**：三套方案按数据特征选型——空值缓存解决穿透；互斥锁与逻辑过期分别解决击穿（强一致 vs 高可用）；TTL 随机化避免雪崩。统一由 `CacheClient` 提供，业务侧只传 key 前缀、ID、类型和失效策略。

**秒杀链路**：Guava 令牌桶挡在入口削峰 → Lua 脚本原子完成"库存校验 + 一人一单 + 减库存" → 发送 MQ 消息立即返回订单号（响应约 26ms）→ 消费者在事务内二次校验一人一单、CAS 扣减数据库库存后落库。同步链路只做资格判定，真正的写入异步化，避免超卖。

**登录与安全**：邮箱验证码 + 滑动窗口限流（Redis ZSet 记录发送时间戳），叠加一级（5 分钟）/ 二级（20 分钟）封禁；登录态存 Redis Hash，双拦截器分离"登录校验"和"token 续期"职责；验证码用后即删。

**信息流**：关注流采用推模式写入粉丝收件箱（ZSet 按时间戳排序），按 score 滚动分页，避免深度分页问题。

**统计**：签到用 BitMap 按用户-月份存储，连续签到通过位运算回溯；UV 用 HyperLogLog 去重统计，内存占用恒定。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 框架 | Spring Boot 2.3.12、Spring MVC、MyBatis-Plus 3.4.3 |
| 语言 / 构建 | Java 8、Maven |
| 数据存储 | MySQL、Redis（Lettuce 连接池） |
| 消息队列 | RabbitMQ（TopicExchange 异步秒杀） |
| 限流 | Guava RateLimiter（令牌桶）、Redis ZSet（滑动窗口） |
| 其他 | Redisson、Hutool、javax.mail（SMTP） |

## 环境要求

- JDK 8
- MySQL 5.7+（本项目在 MySQL 9.x 实测）
- Redis 5.0+（**附近商铺接口需 6.2+**，5.x 不支持 `GEOSEARCH`）
- RabbitMQ 3.8+
- Maven 3.6+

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

### 4. 启动应用

```bash
cd xiangli
mvn spring-boot:run
```

服务地址：`http://localhost:8081`

### 5. 前端

前端已重构为独立的 Vue 3 + Vant 4 移动端 H5 工程，代码在仓库根目录的 `web/`：

```bash
cd web
npm install
npm run dev          # http://localhost:5173
```

开发期由 Vite 代理转发（`/api/**` → `8081/**`，`/imgs/**` → `8081/imgs/**`），无需处理跨域。构建产物 `web/dist` 交给 Nginx 托管，部署步骤见 `web/deploy/README.md`。

前端已支持 PWA：可添加到主屏幕、静态资源离线可用（接口不缓存，保证秒杀与登录态实时）。

图片上传目录改由配置项 `xiangli.upload.dir` 指定（默认 `./upload/imgs`，相对于 `xiangli` 模块目录），后端通过 `/imgs/**` 对外暴露，不再依赖 Nginx 目录结构。

## 主要接口

| 模块 | 接口 | 说明 |
| --- | --- | --- |
| 用户 | `POST /user/code` | 发送邮箱验证码（含滑动窗口限流） |
| | `POST /user/login` | 验证码登录，返回 token |
| | `POST /user/logout` | 退出登录（删除 Redis 登录态） |
| | `GET /user/me` | 当前登录用户 |
| | `POST /user/sign` / `GET /user/sign/count` | 签到 / 连续签到天数 |
| | `GET /user/uv` | 当日 UV 统计 |
| 商铺 | `GET /shop/{id}`、`GET /shop/of/type`、`GET /shop/of/name` | 商铺查询（缓存） |
| | `GET /shop-type/list` | 店铺类型列表（ZSet 缓存） |
| 秒杀 | `POST /voucher-order/seckill/{id}` | 秒杀下单（令牌桶 + Lua + MQ） |
| 内容 | `POST /blog`、`GET /blog/{id}`、`PUT /blog/like/{id}` | 发布 / 详情 / 点赞 |
| | `GET /blog/of/follow`、`GET /blog/hot` | 关注流 / 热门 |
| 评论 | `POST /blog-comments`、`GET /blog-comments/{blogId}` | 发表评论（支持回复） |
| 关注 | `PUT /follow/{id}/{isFollow}`、`GET /follow/common/{id}` | 关注 / 共同关注 |
| 上传 | `POST /upload/blog` | 图片上传（返回 `/blogs/x/y/uuid.png`） |
| 静态 | `GET /imgs/**` | 上传目录的图片直出 |

## 项目结构

```
hm-dianping/
├── web/                        # 前端（Vue 3 + Vite + Vant 4）
│   └── src/{api,components,router,stores,styles,utils,views}
└── xiangli/
    ├── config/                 # 本地私有配置（gitignored，含 SMTP 凭据）
    ├── upload/imgs/            # 图片上传目录（gitignored）
    └── src/main/
        ├── java/com/xiangli/
        │   ├── config/         # MVC（拦截器 / CORS / 静态资源）、MyBatis-Plus、Redis、RabbitMQ
        │   ├── controller/     # 接口层
        │   ├── service/impl/   # 业务实现（缓存、秒杀、登录、社交）
        │   ├── mq/             # MQ 生产者 / 消费者
        │   ├── utils/          # CacheClient、RedisIdWorker、MailUtils 等
        │   └── entity/dto/mapper/
        └── resources/
            ├── application.yaml    # 主配置（SMTP 留空、上传目录）
            ├── seckill.lua         # 秒杀原子脚本
            └── db/xiangli.sql      # 建表与初始化数据
```

## 路线图

- [x] 后端核心功能与性能优化（缓存体系 / 秒杀 / 限流 / 异步下单）
- [x] 前端界面重构（Vue 3 + Vant 4，8 个页面覆盖全部接口）
- [ ] 服务器部署上线

## 说明

- 附近商铺等 GEO 接口需要 Redis 6.2+，低版本会因不支持 `GEOSEARCH` 而不可用。
- `tb_user.phone` 为 `varchar(100)`，账号兼容邮箱与手机号两种形式。
- 单条笔记详情 `/blog/{id}` 允许游客浏览，`/blog/of/**`、`/blog/likes/**` 仍需登录。
- 本仓库不包含任何邮箱授权码 / 密码凭据，请勿将凭据提交到公开仓库。

## 常见问题

**邮件发送报 `PKIX path building failed`（JDK 8 证书库过旧）**

低版本 JDK 8（如 8u05）自带的 cacerts 缺少部分现代根证书，访问 SMTP 时 TLS 校验失败。解决方案：用较新 JDK 的证书库生成 JKS 信任库，启动时指定：

```bash
keytool -importkeystore -srckeystore "<新JDK>/lib/security/cacerts" -srcstorepass changeit \
  -destkeystore config/cacerts.jks -deststoretype JKS -deststorepass changeit -noprompt

java -Djavax.net.ssl.trustStore=config/cacerts.jks -jar target/xiangli-0.0.1-SNAPSHOT.jar
```

或将 JDK 升级到 8u301+ 等较新的 8 系版本，其证书库已包含所需根证书。
