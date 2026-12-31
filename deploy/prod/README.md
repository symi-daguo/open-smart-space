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

# 3) 初始化 / 升级数据库（幂等；首次导入 01~04 与全部历史迁移，预期 244 张表）
bash deploy/prod/init-db.sh

# 4) 启动后端 + nginx（仅 nginx 暴露 HTTP_PORT / HTTPS_PORT）
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env up -d

# 5) 冒烟
curl -k -I https://127.0.0.1/                 # 管理端 200
curl -s -o /dev/null -w '%{http_code}\n' -k https://127.0.0.1/admin-api/saas/brand/get   # 免登录接口 200
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env ps
```

访问 `https://<域名>/`，默认管理员 `admin / admin123` —— **首次登录后立即修改口令**，并在「平台设置 → 品牌白标」替换品牌信息。

## 正式 HTTPS 证书（签发 / 续期 / 替换 / 权限检查）

> 本节区分「隔离演练用自签证书」与「正式上线」：临时演练 / 内网演示可用 `openssl req -x509` 自签；对外正式环境必须使用受信任 CA 签发的证书，并按下述清单逐项检查。

### 1. 签发（首次部署）

- 证书覆盖正式域名（含必要 SAN，如裸域 `example.com` 与 `www.example.com`）；IP 直连 / 纯内网演示除外。
- 签发方式二选一：
  - **ACME（Let's Encrypt 等）**：80 端口可达时用 certbot / acme.sh 走 http-01 校验；模板已放行 `/.well-known/acme-challenge/`（nginx 80 端口 server 块），校验通过后其余路径才跳转 HTTPS。
  - **云厂商 / 内部 CA**：在控制台提交 CSR 签发，下载 Nginx 格式证书包。
- 落地文件（与 compose 挂载路径一致）：
  - `deploy/prod/certs/fullchain.pem`：叶子证书 + 中间链（fullchain，不能只放叶子证书，否则部分客户端链不完整）；
  - `deploy/prod/certs/privkey.pem`：私钥（PEM 格式）。
- 证书与私钥均不入库（`.gitignore` 已忽略 `*.pem` / `*.key` / `prod/certs/`）。

### 2. 权限检查

```bash
# 目录与文件属主按部署账号设置；私钥必须 600，证书 644，目录 700/755
chmod 700 deploy/prod/certs
chmod 644 deploy/prod/certs/fullchain.pem
chmod 600 deploy/prod/certs/privkey.pem
ls -l deploy/prod/certs   # 核对属主与权限
```

- nginx 容器以只读方式挂载 `./certs:/etc/nginx/certs:ro`，容器内不提供写权限；
- `.env` 文件权限 600；口令 / 密钥不落日志、不进仓库、不进对外截图。

### 3. 校验证书链与有效期

```bash
# 查看主体 / 签发者 / 有效期 / SAN
openssl x509 -in deploy/prod/certs/fullchain.pem -noout -subject -issuer -dates -ext subjectAltName

# 在线校验链完整性（替换为实际域名；经 nginx 443 端口）
openssl s_client -connect <域名>:443 -servername <域名> -showcerts </dev/null
```

- 确认链中包含中间证书、叶子证书未过期、SAN 与访问域名一致；
- HSTS（模板已带 `Strict-Transport-Security`）只有在证书受信任、链完整、域名匹配的前提下才安全；证书未就绪前不要提前对外宣称 HSTS 站点。

### 4. 续期 / 替换

- **到期前续期**：ACME 方式到期前自动续期（定时任务执行 `certbot renew` 或 acme.sh 续期）；云厂商证书到期前重新下载替换。
- **替换步骤**（先备份旧证书）：
  1. 备份现有 `certs/` 目录；
  2. 放入新的 `fullchain.pem` / `privkey.pem`，按第 2 步设置权限；
  3. 按第 3 步校验新证书链与有效期；
  4. 热加载：`docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env exec nginx nginx -s reload`（必要时 `restart nginx`）；
  5. 浏览器或 `curl -vk https://<域名>/` 复测证书告警与链完整性。
- **到期监控**：登记证书有效期，到期前至少留出 1~2 周余量，过期前告警。
- **私钥轮换**：更换私钥后同步在 CA 侧更新登记；旧私钥及时作废。

### 5. 常见问题

- 浏览器提示证书不受信：多为 `fullchain.pem` 缺中间链，或叶子 / 中间证书顺序错误；
- 非标端口部署（`HTTPS_PORT` 非 443）：301 跳转保留自定义端口；标准 443 部署不显示 `:443`（实测见下文本轮记录）；
- 自签证书仅用于隔离测试 / 内网演示，外网访问会告警，不能作为正式证书。

## 目录说明

| 路径 | 说明 |
|---|---|
| `docker-compose.yml` | 生产四服务编排（postgres / redis / saas-server / nginx），数据卷为 `./data/*` 宿主目录 |
| `config/application-prod.yaml` | 包外配置（prod profile）：数据源 / Redis / Quartz jdbc / 免登录白名单 / 文件日志落点 `logging.file.name=/app/logs/yudao-server.log`；**不含明文口令** |
| `nginx.prod.conf.template` | HTTPS 反代模板（由官方 nginx 镜像 envsubst 渲染，`${SERVER_NAME}` 来自 `.env`） |
| `init-db.sh` | 幂等数据库初始化 / 迁移（与 `deploy/local/up.sh` 同序） |
| `backup.sh` | `pg_dump` + `./data` 打包 + 自动清理过期备份 |
| `certs/` | 证书目录（不入库） |
| `data/` | 运行数据（postgres / redis / uploads / space-packages，不入库） |
| `logs/` | 后端文件日志目录（挂载到容器 `/app/logs`，logback 默认 `10MB/文件 × 保留 7 天 / 总量 300MB` 自动滚动；阈值可经 `LOG_ROLLING_MAX_FILE_SIZE` / `LOG_ROLLING_MAX_HISTORY` / `LOG_ROLLING_TOTAL_SIZE_CAP` 环境变量覆盖，不设则保持默认；独立于 `data/`，不进入 `backup.sh` 业务归档，不入库） |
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

# 4) 校验：public 表数量 244、admin 用户存在、核心表有记录
docker exec -e PGPASSWORD=${DRILL_PASSWORD} drill-postgres \
  psql -U ${DRILL_USER} -d ${DRILL_DB} -t -A -c \
  "select count(*) from information_schema.tables where table_schema='public';"   # 应为 244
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

### v1.2.0 备份恢复与升级回滚演练记录

本轮在本地演示栈（PostgreSQL 18 + pgvector，镜像 `pgvector/pgvector:pg18`，库 `saas` / 用户 `saas`）上按上文隔离口径实测一遍备份→恢复→校验，并在独立临时容器 / 临时卷上演练 1.1.8 ↔ 1.2.0 升级与回滚。演练全程不复用、不挂载、不修改生产或本地演示的数据卷与容器；临时资源演练后已清理。

**环境与口径**

- 隔离演练使用独立临时容器名、独立临时卷、`127.0.0.1` 高位端口；口令为演练临时占位，不进仓库、不写入日志。
- 备份方式与 `deploy/prod/backup.sh` 第 1 步同参数：`pg_dump --no-owner | gzip -9`；生产经 `docker compose exec` 指向生产 postgres，演练经 `docker exec` 指向本地演示库，两者导出格式一致、可互相恢复。
- 校验脚本：仓库根目录 `PG_CONTAINER=<临时容器> python3 scripts/verify-schema.py`（只读，不改数据）。

**备份 → 隔离恢复实测**

| 项 | 实测结果 |
|---|---|
| 备份文件大小（压缩后） | 985,020 B（约 0.94 MiB） |
| 备份文件大小（解压后） | 5,627,734 B（约 5.37 MiB），压缩比 82.4% |
| 备份耗时 | 约 1 s（单机小数据集，近似值） |
| gzip 完整性校验 | 通过（`gunzip -t`） |
| 恢复临时容器 | 独立容器名 / 独立卷 / 高位端口，恢复耗时约 3 s（近似 RTO） |
| 恢复后 public 表数量 | 241（与源库一致） |
| `verify-schema.py` 校验 | PASS（扫描 DO 145 个、库表 241 张）；源库同脚本同样 PASS |

代表性表行数：源库与隔离恢复库逐项一致。

| 表 | 行数（源库 = 恢复库） |
|---|---|
| `system_users` | 5 |
| `brand_config` | 1 |
| `plan_main` | 5 |
| `crm_requirement` | 5 |
| `iot_space_package` | 4 |
| `crm_customer` | 25 |
| `mkt_campaign` | 4 |

**升级演练（1.1.8 → 1.2.0，全部在第二套临时容器 / 临时卷）**

1. 从备份恢复后，在临时库回退 `plan_main` 的三个 v1.2.0 新增列（`ai_ext_plan_id` / `ai_cover_url` / `ai_synced_at`），模拟 1.1.8 结构；
2. 先对该 1.1.8 形状库做一次「升级前备份」`pg_dump` 留存（984,931 B，约 1 s，作为回滚基线）；
3. 应用 `backend/sql/migrations/1.2.0.sql`：三列就位；迁移脚本连续重复执行 3 次，仅提示列已存在跳过，`ON_ERROR_STOP=1` 下无报错（幂等）；核心表行数不变；`verify-schema.py` PASS；
4. 在 1.1.8 形状库上对当前仓库代码跑 `verify-schema.py`：FAIL，报缺上述 3 列（`PlanDO.java`）——即只回滚数据库、不回退后端 jar / 前端 dist，页面与结构校验仍会不通过。

**回滚演练（第三套临时容器 / 临时卷）**

1. 用升级前备份恢复到新的临时库：恢复耗时约 1 s；public 表 241 张，核心表行数与升级前一致；三个 v1.2.0 列不存在；
2. 该 1.1.8 形状库 `verify-schema.py` 同样 FAIL（预期结果，见上）；
3. 回滚后再次应用 `1.2.0.sql`：三列重新就位，`verify-schema.py` PASS，升级路径幂等、可重复。

**命令摘要（占位符，口令 / 端口 / 路径按实际环境替换）**

```bash
# 备份（与 backup.sh 第 1 步同参数；生产走 compose exec，演练走 docker exec）
pg_dump -U <user> -d <db> --no-owner | gzip -9 > <dump>.sql.gz

# 启动隔离临时 postgres（独立名 / 卷 / 高位端口，勿复用生产或本地演示资源）
docker run -d --name <drill-pg> -p 127.0.0.1:<port>:5432 -v <drill-vol>:/var/lib/postgresql \
  -e POSTGRES_DB=<db> -e POSTGRES_USER=<user> -e POSTGRES_PASSWORD=<drill-password> \
  pgvector/pgvector:pg18

# 恢复（ON_ERROR_STOP=1，出错即失败）
gunzip -c <dump>.sql.gz | docker exec -i <drill-pg> psql -U <user> -d <db> -v ON_ERROR_STOP=1 -q

# 结构一致性校验
PG_CONTAINER=<drill-pg> python3 scripts/verify-schema.py
```

**结论与已知限制**

- 备份 → 隔离恢复链路可用：逻辑备份可在干净临时实例完整还原，表结构与代表性数据一致，结构校验通过；1.1.8 ↔ 1.2.0 升级 / 回滚可走「升级前逻辑备份 + 幂等迁移」闭环。
- **回滚必须数据库、后端、前端同时进行**：单独回退数据库列后，当前版本后端代码与前端页面仍按 v1.2.0 结构取数，会触发缺列错误；需要连同后端 jar 与前端 dist 一起回退到对应版本。
- 列回滚会丢弃 `ai_*` 对接字段中已有的业务数据，只能靠升级前备份恢复；`1.2.0.sql` 只做加法（`IF NOT EXISTS` 守卫），不提供反向 DROP 迁移。
- 本轮数据集量小（解压约 5.4 MiB），耗时为单机本地近似值，不代表生产负载下的真实 RTO / RPO；生产演练应在接近实际数据量的环境复测。
- 隔离演练只覆盖数据库层只读校验；`deploy/local/verify.sh` 中的登录、品牌接口、nginx、Redis 冒烟需要完整后端栈，本轮未在隔离环境拉起。
- `backup.sh` 第 2 步打包的 `./data`（uploads、3D 空间包目录）不在数据库逻辑备份范围内；文件类资产必须单独打包并异地留存，无法从数据库备份重建。

## v1.2.2 生产完整栈隔离实测记录

- **方式**：使用 v1.2.2 构建产物（后端 `yudao-server.jar`、admin `dist-prod`、diagnosis `dist`、promo 静态目录）与 `deploy/prod` 模板，在独立临时副本中按生产 compose 实际拉起 PostgreSQL 18 + Redis 8.2 + 后端 + nginx 四服务；临时随机口令、自签证书、备用端口（HTTP 18088 / HTTPS 18443），不触碰本地演示栈或线上环境；验收后 `down -v --remove-orphans` 并删除临时目录，仓库无临时文件残留。
- **数据库与启动**：`init-db.sh` 导入种子与全部迁移成功，public 基表 **241** 张；四个服务均为 healthy；后端 prod profile 启动耗时约 20–25 s。
- **HTTPS 与接口（经 nginx 自签 HTTPS）**：`GET /` → 200（标题「智能空间平台」）；`POST /admin-api/system/auth/login` → 200 `code=0` 且下发 token；`GET /admin-api/system/auth/get-permission-info`（有效 token）→ 200 `code=0` `super_admin`，无效 token → `code=401`；`GET /admin-api/saas/brand/get` → 200 `code=0`（中性品牌）；`/diagnosis/`、`/promo/` → 200；`/v3/api-docs`、`/doc.html`、`/swagger-ui/**`、`/swagger-resources`、`/webjars`、`/actuator/**`、`/druid/` 在 nginx 边缘与直连后端 **均为 404**（双层拦截）。
- **资源上限与日志驱动（`docker inspect` 实际值）**：`HostConfig.Memory` 分别为 postgres 1,610,612,736 B（1536 MiB）、redis 536,870,912 B（512 MiB）、saas-server 2,684,354,560 B（2560 MiB）、nginx 134,217,728 B（128 MiB），与 compose 声明一致；四容器 `LogConfig.Type=json-file`、`max-size=50m`、`max-file=5`；空闲 RSS 约 postgres 70.4 MiB、redis 67.6 MiB、server 1.301 GiB、nginx 12.1 MiB，无 OOM/异常重启。
- **文件日志落点**：容器内 `/app/logs/yudao-server.log` 与宿主 `./logs` 挂载同步（实测 25,016 B，字节数与 MD5 一致，含启动与请求日志）；全盘扫描 `LOG_FILE_IS_UNDEFINED*` 容器内与宿主均为 **0**；空闲约 100 s 文件日志增量 0、ERROR 0，WARN 14 条均为启动期框架 `BeanPostProcessorChecker` 提示；可写层 nginx 3.9 KB / server 32.8 KB / redis 0 / postgres 68 B，无异常增长。
- **结论与局限**：生产完整栈按预期工作；10MB 切档 / 7 天 / 300MB 回收属运行期滚动行为，空闲实测未触发切档，长稳/压测阶段需再复核；生产需使用正式证书。非标端口下 HTTP→HTTPS 301 跳转未保留自定义端口，标准 80/443 部署不受影响。

## v1.2.3 隔离实测记录（日志滚动阈值可覆盖 + 非标端口 301 修复）

- **方式**：在 `/tmp` 隔离副本中按生产 compose 拉起 PostgreSQL 18 + Redis 8.2 + 后端 + nginx 四服务；临时随机口令、自签证书、备用端口 HTTP 18088 / HTTPS 18443；容器名 `oss-prod-*`、项目名 `oss-prod-test`；不触碰本地演示栈（28081 / 28080 / 25432 / 26379）与任何线上环境；验收后临时容器 / 网络 / 卷 / 目录全部清理。
- **变更点**：
  - `logback-spring.xml`：`maxFileSize` / `maxHistory` / `totalSizeCap` 支持环境变量 `LOG_ROLLING_MAX_FILE_SIZE` / `LOG_ROLLING_MAX_HISTORY` / `LOG_ROLLING_TOTAL_SIZE_CAP` 覆盖；未设置时严格保持默认 **10MB / 7 / 300MB**；
  - `docker-compose.yml`：三个日志阈值变量按列表透传（仅在 `.env` 显式设置时进入容器，未设置则不注入）；nginx 服务透传 `HTTPS_PORT`；
  - `nginx.prod.conf.template`：HTTP→HTTPS 301 在非标端口保留 `:端口`，标准 443 不输出 `:443`。
- **日志滚动实测（小阈值压测）**：
  - 第一阶段（`maxFileSize=5KB`、`maxHistory=5`、`totalSizeCap=15KB`）：启动即产生 `yudao-server.log.<日期>.0.log` / `.1.log`；重启与请求加压后旧归档被总量上限回收，归档总量稳定在 10.3KB ≤ 15KB（仅保留最新两份）。
  - 第二阶段（`maxFileSize=5KB`、`maxHistory=3`、`totalSizeCap=100KB`）：两轮共 1000 次请求加压；连同首阶段启动 / 重启，当日累计触发 37 次切档（索引 0–36）；归档保留 19 份、97,940 B ≈ 95.8 KiB ≤ 100KB，最旧归档（索引 0–17）被总量上限回收，最新索引至 36。
  - **logback 语义说明**：`maxHistory` 按周期（天）裁剪，跨周期才删除旧归档；同一天内的文件份数与总量由 `totalSizeCap` 约束。短周期隔离演练无法跨天，`maxHistory` 的跨天裁剪未在本轮实测；生产默认 7 天 + 300MB 上限与历史版本一致。
  - 默认策略核对：不传任何 `LOG_ROLLING_*` 变量时，容器环境无这些变量；解包 jar 内 `logback-spring.xml` 确认默认值 10MB / 7 / 300MB，prod profile 启动 healthy，容器内与宿主均无 `LOG_FILE_IS_UNDEFINED*` 文件，文件日志双向同步（MD5 一致）。
- **301 跳转实测**：
  - 非标端口（HTTP 18088 → HTTPS 18443）：`curl -I http://127.0.0.1:18088/` → `301 Location: https://127.0.0.1:18443/`；深链带查询串 `/some/deep/path?foo=bar&baz=1` 跳转完整保留；`Host` 头为 `demo.example.com` 时跳转 `https://demo.example.com:18443/`。
  - 标准 443 分支（独立临时 nginx，`HTTPS_PORT=443`，宿主高位端口 18089 / 18444，不占用本机 80 / 443）：`curl -I http://127.0.0.1:18089/` → `301 Location: https://127.0.0.1/`，不出现 `:443`；接口路径跳转同样不带端口。
  - HTTPS 复测：首页 / `/admin-api/saas/brand/get` / `/diagnosis/` / `/promo/` 均 200；两份 nginx 配置 `nginx -t` 通过。
- **局限**：本轮隔离测试使用现有 1.2.2 jar 在临时副本中刷新包内 `logback-spring.xml` 资源项后执行（验证日志滚动与 301 行为）；随后已用 JDK 25 正式 `mvn -B -o -DskipTests install` 产出 1.2.3 jar 并核对包内 `logback-spring.xml` 默认值 / 环境变量占位与 `server-version=1.2.3` 同源码一致，但未再用 1.2.3 jar 重跑整套隔离生产栈；`maxHistory` 跨天裁剪、长稳压测与真实大日志量回收需在后续环境复测。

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
- [ ] 配置正式 HTTPS 证书并开启自动续期（签发 / 权限 / 链校验 / 续期替换见上文「正式 HTTPS 证书」一节）；
- [ ] 接口文档 / 监控面板 / 数据库控制台在边缘 404：`/v3/api-docs`、`/swagger-ui`、`/doc.html`、`/actuator`、`/druid`（nginx 模板已拦截；prod 配置已关闭 springdoc / knife4j，actuator 仅暴露 health 且不显示明细）；
- [ ] HTTPS 响应携带 HSTS 与 `X-Content-Type-Options: nosniff`，`server_tokens off`（Server 头不暴露版本号）；
- [ ] 配置 `backup.sh` 定时任务并按上文「隔离恢复演练」在独立环境演练一次；
- [ ] 确认 `deploy/prod/logs/` 可写、容器内 `/app/logs/yudao-server.log` 正常轮转（不应出现 `LOG_FILE_IS_UNDEFINED` 文件），日志不进入备份归档；
- [ ] 确认 compose 内存上限（`saas-server 2560m` / `postgres 1536m` / `redis 512m` / `nginx 128m`）与宿主内存匹配；若调整 `JAVA_XMX`，保持 `mem_limit ≥ Xmx + 1.5 GiB`；
- [ ] 如对接本地 ASR / 大模型，按 `docs/deployment.md` 的「本地离线 ASR」与「AI 能力配置」在管理端填写，密钥只存库内加密字段。

## 说明

- 本模板在仓库内以 `docker compose config` 做过语法校验，并在测试环境以自签证书 + 独立端口完成一次「初始化 → 登录 → 健康检查」冒烟；生产域名 / 证书 / 防火墙策略由部署方按实际环境填写。
- 图形验证码默认关闭；如需开启，前后端必须同时开启（后端 `CAPTCHA_ENABLE=true`、前端构建 `VITE_APP_CAPTCHA_ENABLE=true`），详见上文「密钥与轮换说明」，并确认 `aj.captcha` 缓存为 redis。
- 可选 HA 容器栈见 `deploy/ha-stack/`；本地开发栈见 `deploy/local/`。