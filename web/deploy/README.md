# 部署说明

目标结构：Nginx 托管前端静态资源、反代 `/api` 与 `/imgs`；Spring Boot 只监听本机 8081。

```
浏览器 ──► Nginx :80 ──┬─► /            静态文件（web/dist）
                       ├─► /api/**  ────► Spring Boot :8081
                       └─► /imgs/** ────► 上传目录，缺失时回落到后端 :8081
```

## 一、服务器准备

- JDK 8（8u301+ 自带新证书库，可省掉 `-Djavax.net.ssl.trustStore`）
- MySQL 5.7+、Redis **6.2+**（附近商铺依赖 `GEOSEARCH`）、RabbitMQ 3.8+
- Nginx 1.18+

## 二、后端

```bash
# 1. 本地打包
cd xiangli
mvn clean package -DskipTests

# 2. 上传（jar + 私有配置）
ssh root@host 'mkdir -p /opt/xiangli /var/log/xiangli /var/www/xiangli-upload/imgs'
scp target/xiangli-0.0.1-SNAPSHOT.jar root@host:/opt/xiangli/
scp -r config root@host:/opt/xiangli/          # SMTP 凭据 + cacerts.jks，不要进 git

# 3. 权限（服务以 www-data 运行，要能写日志和上传目录）
ssh root@host 'chown -R www-data:www-data /opt/xiangli /var/log/xiangli /var/www/xiangli-upload'

# 4. 注册服务
scp deploy/xiangli.service root@host:/etc/systemd/system/
ssh root@host 'systemctl daemon-reload && systemctl enable --now xiangli'
```

`application.yaml` 里把 `xiangli.upload.dir` 指向 `/var/www/xiangli-upload/imgs`（绝对路径），这样 Nginx 的 `root` 和后端写的是同一份文件。

## 三、前端

```bash
cd web
npm ci
npm run build          # 产物在 dist/
rsync -avz --delete dist/ root@host:/var/www/xiangli/
```

Nginx 配置：

```bash
scp deploy/nginx.conf root@host:/etc/nginx/conf.d/xiangli.conf
ssh root@host 'nginx -t && systemctl reload nginx'
```

配置里的 `server_name`、`root`、`alias` 三处按实际路径改。

## 四、上线自检

```bash
# 接口通（不带 token 也应返回分类）
curl -s http://host/api/shop-type/list | head -c 120

# 单条笔记游客可读
curl -s -o /dev/null -w '%{http_code}\n' http://host/api/blog/1

# 关注流必须 401
curl -s -o /dev/null -w '%{http_code}\n' 'http://host/api/blog/of/follow?lastId=1&offset=0'

# 图片（先在后台上传一张，路径以接口返回为准）
curl -s -o /dev/null -w '%{http_code}\n' http://host/imgs/blogs/x/y/z.png

# PWA 清单与 SW
curl -s http://host/manifest.webmanifest | head -c 80
curl -s -o /dev/null -w '%{http_code}\n' http://host/sw.js
```

浏览器打开 DevTools → Application：
- Manifest 显示名称与图标，可「添加到主屏幕」
- Service Worker 状态 activated
- 断网刷新应能打开首页壳（接口会失败，属正常）

## 五、发布更新

1. 前端重新 `npm run build` 并 `rsync`；
2. **改了 `public/sw.js` 或缓存策略时，把文件顶部 `VERSION` 加一**（`xiangli-v1` → `xiangli-v2`），否则老客户端可能继续用旧缓存；
3. 后端 `mvn package` 后替换 jar，`systemctl restart xiangli`。

## 六、常见问题

**`/api` 返回 404 或 502**
先看 `proxy_pass` 结尾有没有 `/`：`http://127.0.0.1:8081/` 才会去掉 `/api` 前缀；再看 `systemctl status xiangli`。

**上传图片 404**
`/imgs/` 用 `root /var/www/xiangli-upload`（`$uri` 自带 `/imgs/` 前缀，不要用 `alias` + `try_files`，容易拼错路径）；确认它和 `xiangli.upload.dir` 指向同一目录，且权限给了运行用户。分类图标这类随 jar 分发的种子资源走 `try_files` 回落到后端，后端 8081 不通时它们也会 404。

**更新后页面还是旧的**
`index.html` 与 `sw.js` 都要 `Cache-Control: no-cache`（配置里已加），必要时提升 SW 的 `VERSION`。

**邮箱验证码发不出（PKIX path building failed）**
JDK 8 证书库过旧，按 README 生成 `config/cacerts.jks` 并在启动参数里指定 `-Djavax.net.ssl.trustStore`。
