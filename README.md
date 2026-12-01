# 黑马点评 HMDP

基于《黑马程序员 · Redis 实战》黑马点评课程的完整实现，并在课程功能之上移植了社区改进版 [haopengmai/dianping](https://github.com/haopengmai/dianping) 的 4 项优化：**登录滑动窗口限流、秒杀令牌桶限流、RabbitMQ 异步下单、邮箱验证码登录**。

## 功能特性

**商户**
- 商铺查询，缓存穿透（空值缓存）/ 击穿（互斥锁、逻辑过期两种方案）/ 雪崩防护，统一封装在 `CacheClient`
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

**博客与社交**
- 探店博客发布，点赞（ZSet Top 排行），滚动分页 Feed 流（关注 / 热门）
- 好友关注、共同关注、关注流
- 博客评论与回复

**附近与上传**
- 附近商铺查询（GEO 实现，注意：`GEOSEARCH` 需要 Redis 6.2+）
- 博客图片上传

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

RabbitMQ 可用 Docker 快速启动（创建管理员账号 `hmdp / 123456`）：

```bash
docker run -d --name rabbitmq \
  -p 5672:5672 -p 15672:15672 \
  -e RABBITMQ_DEFAULT_USER=hmdp \
  -e RABBITMQ_DEFAULT_PASS=123456 \
  rabbitmq:3.9-management
```

## 快速开始

### 1. 初始化数据库

SQL 脚本不包含建库语句，需要先建库再导入：

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS hmdp DEFAULT CHARSET utf8mb4"
mysql -uroot -p hmdp < hm-dianping/src/main/resources/db/hmdp.sql
```

> `tb_user.phone` 已扩为 `varchar(100)`，以兼容邮箱作为登录账号（手机号最长 11 位，邮箱可能更长）。

### 2. 启动中间件

确保本机 Redis（默认 `127.0.0.1:6379`）、RabbitMQ（默认 `127.0.0.1:5672`）和 MySQL（默认 `127.0.0.1:3306`）已启动。

### 3. 配置

- 数据库 / Redis / RabbitMQ 连接信息在 `hm-dianping/src/main/resources/application.yaml`，默认值均为本机地址，按需修改。
- **邮箱验证码需要 SMTP 凭据**：仓库内的 `application.yaml` 只保留空的占位符，实际账号请写入**外部配置文件** `hm-dianping/config/application.yaml`（已被 `.gitignore` 忽略，不会提交）：

```yaml
hmdp:
  mail:
    username: your-qq@qq.com        # QQ 邮箱
    password: your-smtp-auth-code   # QQ 邮箱 SMTP 授权码（非登录密码）
```

获取授权码：QQ 邮箱 → 设置 → 账户 → 开启 POP3/SMTP 服务 → 生成授权码。

> 注意：外部配置按工作目录查找，因此需要在 `hm-dianping` 模块目录下启动应用，否则读不到邮箱配置。

### 4. 启动应用

```bash
cd hm-dianping
mvn spring-boot:run
```

服务地址：`http://localhost:8081`

### 5. 前端页面（可选）

课程配套前端是独立的 nginx 静态页面，不在本仓库内。部署时将 nginx 的 html 目录指向本服务即可；图片上传目录由 `SystemConstants.IMAGE_UPLOAD_DIR` 指定，需与 nginx 静态资源目录保持一致。

## 主要接口

| 模块 | 接口 | 说明 |
| --- | --- | --- |
| 用户 | `POST /user/code` | 发送邮箱/手机验证码（含滑动窗口限流） |
| | `POST /user/login` | 验证码登录，返回 token |
| | `POST /user/logout` | 退出登录 |
| | `GET /user/me` | 当前登录用户 |
| | `POST /user/sign` / `GET /user/sign/count` | 签到 / 连续签到天数 |
| | `GET /user/uv` | 当日 UV 统计 |
| 商铺 | `GET /shop/{id}`、`GET /shop/of/type`、`GET /shop/of/name` | 商铺查询（缓存） |
| | `GET /shop-type/list` | 店铺类型列表（ZSet 缓存） |
| 秒杀 | `POST /voucher-order/seckill/{id}` | 秒杀下单（令牌桶 + Lua + MQ） |
| 博客 | `POST /blog`、`GET /blog/{id}`、`PUT /blog/like/{id}` | 发布 / 详情 / 点赞 |
| | `GET /blog/of/follow`、`GET /blog/hot` | 关注流 / 热门 |
| 评论 | `POST /blog-comments`、`GET /blog-comments/{blogId}` | 发表评论（支持回复） |
| 关注 | `PUT /follow/{id}/{isFollow}`、`GET /follow/common/{id}` | 关注 / 共同关注 |
| 上传 | `POST /upload/blog` | 博客图片上传 |

## 项目结构

```
hm-dianping/
├── config/                     # 本地私有配置（gitignored，含 SMTP 凭据）
└── src/main/
    ├── java/com/hmdp/
    │   ├── config/             # MVC、MyBatis-Plus、Redis、RabbitMQ 配置
    │   ├── controller/         # 接口层
    │   ├── service/impl/       # 业务实现（缓存、秒杀、登录、社交）
    │   ├── mq/                 # MQ 生产者 / 消费者
    │   ├── utils/              # CacheClient、RedisIdWorker、MailUtils 等
    │   └── entity/dto/mapper/
    └── resources/
        ├── application.yaml    # 主配置（SMTP 留空）
        ├── seckill.lua         # 秒杀原子脚本
        └── db/hmdp.sql         # 建表与初始化数据
```

## 与课程原版的差异

| 优化 | 实现 |
| --- | --- |
| 登录限流 | Redis ZSet 滑动窗口，替代"60 秒内 1 次"的简单限制，增加一/二级封禁 |
| 秒杀异步 | RabbitMQ TopicExchange 替代 Redis Stream + 消费者组 + pending-list 补偿 |
| 秒杀限流 | Guava RateLimiter 令牌桶（10 QPS）挡在业务入口 |
| 登录方式 | SMTP 邮箱验证码，兼容手机号字段 |

## 致谢

- 课程：[黑马程序员 Redis 实战](https://www.bilibili.com/video/BV1cr4y1671t)
- 优化参考：[haopengmai/dianping](https://github.com/haopengmai/dianping)

> 安全提示：本仓库不包含任何邮箱授权码 / 密码凭据，请勿将凭据提交到公开仓库。
