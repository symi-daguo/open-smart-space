# 生产部署模板（Docker Compose + HTTPS）

适用：一台 Linux 主机（2 核 4G 起步，建议 4 核 8G）用 Docker Compose 跑完整栈：
PostgreSQL 18（pgvector）+ Redis 8.2（AOF）+ 后端（JDK 25）+ nginx（HTTPS 反代 + 静态前端）。
与 `deploy/local/` 的区别：生产不关 fsync、不开本地演示低内存参数、数据库 / Redis 不映射宿主端口、全部口令走环境变量。

## 前置

- Docker Engine 24+ 与 Compose v2；`openssl`；
- 已构建三件产物（仓库不提交构建产物）：
  ```bash
  cd backend && mvn -B -DskipTests -Dmaven.test.skip=true package && cd ..
  cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
  cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..
  ```

## 首次部署

```bash
cd <仓库根目录>

# 1) 生成配置并填写口令（PG_PASSWORD / REDIS_PASSWORD / SAAS_SECRET_KEY，均用 openssl rand -hex 24）
cp deploy/.env.example deploy/prod/.env
vi deploy/prod/.env

# 2) 放置 HTTPS 证书（fullchain.pem + privkey.pem；自签或正式证书均可）
mkdir -p deploy/prod/certs
# 自签示例（正式环境请替换为 Let's Encrypt / 云厂商证书）：
# openssl req -x509 -newkey rsa:2048 -nodes -days 365 \
#   -keyout deploy/prod/certs/privkey.pem -out deploy/prod/certs/fullchain.pem \
#   -subj "/CN=smart-space.example.com"

# 3) 初始化 / 升级数据库（幂等；首次导入 01~04 与全部历史迁移，预期 241 张表）
bash deploy/prod/init-db.sh

# 4) 启动后端 + nginx（仅 nginx 暴露 HTTP_PORT / HTTPS_PORT）
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env up -d

# 5) 冒烟
curl -k -I https://127.0.0.1/                 # 管理端 200
curl -s -o /dev/null -w '%{http_code}\n' -k https://127.0.0.1/admin-api/saas/brand/get   # 免登录接口 200
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env ps
```

访问 `https://<域名>/`，默认管理员 `admin / admin123` —— **首次登录后立即修改口令**，并在「平台设置 → 品牌白标」替换品牌信息。

## 目录说明

| 路径 | 说明 |
|---|---|
| `docker-compose.yml` | 生产四服务编排（postgres / redis / saas-server / nginx），数据卷为 `./data/*` 宿主目录 |
| `config/application-prod.yaml` | 包外配置（prod profile）：数据源 / Redis / Quartz jdbc / 免登录白名单；**不含明文口令** |
| `nginx.prod.conf.template` | HTTPS 反代模板（由官方 nginx 镜像 envsubst 渲染，`${SERVER_NAME}` 来自 `.env`） |
| `init-db.sh` | 幂等数据库初始化 / 迁移（与 `deploy/local/up.sh` 同序） |
| `backup.sh` | `pg_dump` + `./data` 打包 + 自动清理过期备份 |
| `certs/` | 证书目录（不入库） |
| `data/` | 运行数据（postgres / redis / uploads / space-packages，不入库） |
| `backups/` | 备份输出（不入库） |

## 升级

```bash
git pull && 重新构建后端 jar 与前端 dist
bash deploy/prod/init-db.sh                                          # 幂等迁移
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env up -d
```

## 备份与恢复

```bash
bash deploy/prod/backup.sh     # 输出 deploy/prod/backups/db-<时间>.sql.gz + files-<时间>.tar.gz（权限 600）
```

建议 crontab 每日定时执行 `backup.sh` 并同步到异地存储。

### 隔离恢复演练（不上生产库）

上线前至少演练一次恢复；以下步骤在**临时容器 / 临时库 / 独立端口 / 独立卷**上进行，全程不挂载生产数据卷、不写生产库，验证完成后清理临时资源。命令中的端口、容器名、卷名按本机实际情况替换：

```bash
# 0) 变量（独立资源，勿与生产 postgres 容器 / 数据卷同名）
DRILL_PORT=15432; DRILL_DB=saas; DRILL_USER=saas; DRILL_PASSWORD=drill-temp-password
DUMP=/tmp/db-<时间>.sql.gz

# 1) 从备份文件恢复（或从生产库 pg_dump 导出到 $DUMP）
gunzip -c "$DUMP" | head -1 >/dev/null   # 仅校验压缩包可读，不落生产库

# 2) 启动临时 pgvector 容器（独立端口 + 独立临时卷）
docker volume create drill-pg-data
docker run -d --name drill-postgres -p 127.0.0.1:${DRILL_PORT}:5432 \
  -v drill-pg-data:/var/lib/postgresql \
  -e POSTGRES_DB=${DRILL_DB} -e POSTGRES_USER=${DRILL_USER} -e POSTGRES_PASSWORD=${DRILL_PASSWORD} \
  pgvector/pgvector:pg18

# 3) 等待就绪后恢复到临时库（ON_ERROR_STOP=1，出错即失败）
docker exec -i -e PGPASSWORD=${DRILL_PASSWORD} drill-postgres \
  psql -U ${DRILL_USER} -d ${DRILL_DB} -v ON_ERROR_STOP=1 -q < <(gunzip -c "$DUMP")

# 4) 校验：public 表数量 241、admin 用户存在、核心表有记录
docker exec -e PGPASSWORD=${DRILL_PASSWORD} drill-postgres \
  psql -U ${DRILL_USER} -d ${DRILL_DB} -t -A -c \
  "select count(*) from information_schema.tables where table_schema='public';"   # 应为 241
docker exec -e PGPASSWORD=${DRILL_PASSWORD} drill-postgres \
  psql -U ${DRILL_USER} -d ${DRILL_DB} -t -A -c \
  "select username,status from system_users where username='admin';"
docker exec -e PGPASSWORD=${DRILL_PASSWORD} drill-postgres \
  psql -U ${DRILL_USER} -d ${DRILL_DB} -t -A -c "select count(*) from brand_config;"

# 可选：临时起只读后端实例，校验品牌接口与登录（不连生产 Redis / 生产库）。

# 5) 演练结束：清理临时容器、临时卷、本地 dump（生产数据不受影响）
docker rm -f drill-postgres
docker volume rm drill-pg-data
rm -f "$DUMP"
```

> 直接向生产库恢复仅用于真实故障切换；日常演练一律走上面的隔离环境，避免误写生产数据。

## 密钥与轮换说明

以下密钥全部经 `deploy/prod/.env`（模板 `deploy/.env.example`）注入，不写入仓库；用途与轮换影响集中在本节说明，其他文档只做引用。

| 变量 | 用途 | 默认 / 失败策略 | 轮换影响 |
|---|---|---|---|
| `SAAS_SECRET_KEY` | api_key、HA 令牌等业务敏感字段的落库加密；后端取值顺序 `-Dsaas.secret.key` → `SAAS_SECRET_KEY` → `HA_TOKEN_KEY` → mybatis 默认 | 必填，未设置后端拒绝启动 | 更换后，此前用旧密钥加密落库的字段须先用旧密钥解密导出、再用新密钥重写，否则无法还原 |
| `MYBATIS_ENCRYPTOR_PASSWORD` | MyBatis-Plus 加密器兜底密钥（`mybatis-plus.encryptor.password`）；字段加密取值顺序 `SAAS_SECRET_KEY` → `HA_TOKEN_KEY` → 本项，通常无需单独配置 | 默认空；未注入时仍由必填的 `SAAS_SECRET_KEY` 提供业务加密密钥，三者都为空才无法加解密 | 仅在使用本兜底密钥加密时需同步轮换；轮换前先解密旧密文再用新密钥重写并备份 |
| `API_ENCRYPT_ENABLE` | 是否开启接口报文 AES 加解密（`yudao.api-encrypt.enable`） | 默认 `false` 关闭 | 启用 / 关闭都需前后端、客户端保持一致 |
| `API_ENCRYPT_REQUEST_KEY` / `API_ENCRYPT_RESPONSE_KEY` | 报文请求 / 响应 AES 密钥（16/24/32 位） | 默认空 | 轮换必须与客户端同步更换，否则报文无法加解密 |

**图形验证码（前后端同时生效）**：后端 `CAPTCHA_ENABLE=true`（对应 `yudao.captcha.enable`）与前端构建环境变量 `VITE_APP_CAPTCHA_ENABLE=true` 必须同时开启，登录时才会前后端双重验证；只开一侧会导致登录校验不一致（前端要验证码而后端不校验，或反之）。默认两侧均关闭。

## 安全清单（上线前逐项确认）

- [ ] `deploy/prod/.env` 权限 600，口令随机生成（不要复用本地演示口令）；
- [ ] 修改默认管理员 `admin / admin123` 口令，为每位员工建立独立账号；
- [ ] 仅放行 80 / 443（或自定义 `HTTP_PORT` / `HTTPS_PORT`）；数据库、Redis、后端不对公网暴露；
- [ ] 替换 `04-seed.sql` 里的演示数据（演示客户 / 设备 / 合同模板 / 印章 / 联动规则），见根 README「演示数据说明」；
- [ ] 配置正式 HTTPS 证书并开启自动续期；
- [ ] 接口文档 / 监控面板 / 数据库控制台在边缘 404：`/v3/api-docs`、`/swagger-ui`、`/doc.html`、`/actuator`、`/druid`（nginx 模板已拦截；prod 配置已关闭 springdoc / knife4j，actuator 仅暴露 health 且不显示明细）；
- [ ] HTTPS 响应携带 HSTS 与 `X-Content-Type-Options: nosniff`，`server_tokens off`（Server 头不暴露版本号）；
- [ ] 配置 `backup.sh` 定时任务并按上文「隔离恢复演练」在独立环境演练一次；
- [ ] 如对接本地 ASR / 大模型，按 `docs/deployment.md` 的「本地离线 ASR」与「AI 能力配置」在管理端填写，密钥只存库内加密字段。

## 说明

- 本模板在仓库内以 `docker compose config` 做过语法校验，并在测试环境以自签证书 + 独立端口完成一次「初始化 → 登录 → 健康检查」冒烟；生产域名 / 证书 / 防火墙策略由部署方按实际环境填写。
- 图形验证码默认关闭；如需开启，前后端必须同时开启（后端 `CAPTCHA_ENABLE=true`、前端构建 `VITE_APP_CAPTCHA_ENABLE=true`），详见上文「密钥与轮换说明」，并确认 `aj.captcha` 缓存为 redis。
- 可选 HA 容器栈见 `deploy/ha-stack/`；本地开发栈见 `deploy/local/`。