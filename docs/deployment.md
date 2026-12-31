# 部署与运维

## 本地开发 / 验证

见 `deploy/local/README.md`。要点：

```bash
cd backend && mvn -B -DskipTests -Dmaven.test.skip=true package && cd ..
cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..
cd deploy/local && bash up.sh && bash verify.sh
```

本地默认地址与账号：`http://127.0.0.1:28081/`，`admin / admin123`。

## 可选：本地 HA 容器栈

单机 / 内网演示场景可在宿主机单独部署一套 Home Assistant 容器栈，与平台本地栈
（`deploy/local/`）互为独立 compose，端口与生命周期互不并入。目录：`deploy/ha-stack/`。

**前置条件**：Linux、Docker Engine + Compose v2、systemd；端口 8123 / 1880 / 8482 /
1883 / 9001 / 5540 未被占用。

**接入步骤**：

1. 复制 `deploy/ha-stack/.env.example` 为 `.env`，填写：
   - `HAMH_HA_TOKEN`：HA 界面 → 个人资料 → 安全 → 长期访问令牌；
   - `MDNS_INTERFACE`：本机默认路由网卡名（`ip route show default`）；
   - `STACK_DIR`：栈磁盘位置（默认 `/opt/ha-stack`）。
2. 装配：`sudo deploy/ha-stack/scripts/install.sh`（可加 `--no-start --no-systemd`）。
3. 启动并体检：`cd /opt/ha-stack && docker compose up -d`，再跑
   `deploy/ha-stack/scripts/healthcheck.sh`（只读）。
4. 平台管理端「IoT → HA 实例」录入：HA 地址 `http://<宿主内网地址>:8123` 与长期访问
   令牌，保存后用实例页的测试连接 / 健康检查探活。

**注意事项**：

- Home Assistant / Node-RED / Matter Hub 必须 host 网络（mDNS / SSDP 多播）；
  Mosquitto 默认仅绑回环，局域网设备接入需同时改端口映射与 broker 配置。
- Matter Hub 的 mDNS 必须限定在局域网网卡，避免广播泄漏到 `docker0` / `br-*`。
- 备份用 `deploy/ha-stack/scripts/backup.sh`；归档含密钥，模式 600 并异地保管。
- 详细运维、排障与安全边界见 `deploy/ha-stack/README.md`、`OPERATIONS.md`、
  `TROUBLESHOOTING.md`、`SECURITY.md`。

## 生产部署（Docker Compose 模板）

仓库提供 `deploy/prod/` 一键生产模板：PostgreSQL 18（pgvector）+ Redis 8.2（AOF）+ 后端（JDK 25）+ nginx（HTTPS 反代），
仅 nginx 暴露端口，口令全部走 `deploy/prod/.env`（模板 `deploy/.env.example`）。步骤见 `deploy/prod/README.md`，摘要：

```bash
cp deploy/.env.example deploy/prod/.env      # 填 PG_PASSWORD / REDIS_PASSWORD / SAAS_SECRET_KEY
mkdir -p deploy/prod/certs                   # 放入 fullchain.pem / privkey.pem
bash deploy/prod/init-db.sh                  # 幂等初始化 / 迁移（预期 244 张表）
docker compose -f deploy/prod/docker-compose.yml --env-file deploy/prod/.env up -d
bash deploy/prod/backup.sh                   # pg_dump + data 目录打包，保留期可配
```

关键文件：`deploy/prod/docker-compose.yml`（编排）、`deploy/prod/config/application-prod.yaml`（prod profile 包外配置）、
`deploy/prod/nginx.prod.conf.template`（HTTPS 反代模板）、`deploy/prod/init-db.sh`、`deploy/prod/backup.sh`。

## 生产部署检查清单

1. **数据库**：PostgreSQL 18（建议启用 pgvector 扩展），新建空库并按顺序执行 `backend/sql/init/01~04*.sql`，再按文件名顺序重放
   `backend/sql/migrations/*.sql`（幂等）；`bash deploy/prod/init-db.sh` 已完成以上两步。升级前后用 `python3 scripts/verify-schema.py` 校验一致性。1.1.8 迁移为 `crm_requirement` 增加可空 `plan_id` 并放宽 `plan_main.description` 为 `text`；1.2.0 迁移为 `plan_main` 增加可空 `ai_ext_plan_id / ai_cover_url / ai_synced_at`（B-1 对接位），无新增表；1.2.5 迁移新增 `crm_follow_record` / `fin_receivable_plan` / `prj_change_order` 三张表并扩展客户丢单与售后设备保修字段（全库 244 张表），均幂等。v1.2.1 起生产 `application-prod.yaml` 显式配置 `logging.file.name=/app/logs/yudao-server.log`，由 `docker-compose.yml` 挂载 `./logs:/app/logs`（10MB × 7 天 / 总量 300MB 滚动，控制台仍走 json-file 50m×5），并为四个服务设置 `mem_limit`；v1.2.2 已用隔离临时环境按生产 compose 实际拉起完整四服务栈复核（241 表、HTTPS 首页 / 登录 / 品牌接口、文档与监控双层 404、日志挂载与 `LOG_FILE_IS_UNDEFINED` 0、`mem_limit` 与 json-file 50m×5 实际值，详见 `deploy/prod/README.md` 与 `docs/runtime-log-disk-audit.md`）。
2. **配置**：使用 `deploy/prod/config/application-prod.yaml`（prod profile 包外配置）覆盖数据源、Redis / Redisson、Quartz jdbc、
   免登录白名单（`/admin-api/saas/brand/get`、`/admin-api/mp/open/**`）、上传与 3D 空间包落盘目录。
   对外站点根地址（生成演示册绝对链接用）通过 `yudao.web-url` 配置为实际域名。
3. **密钥**：通过环境变量注入，禁止写入仓库：`PG_PASSWORD`（数据源口令）、`REDIS_PASSWORD`、`SAAS_SECRET_KEY`（api_key / HA 令牌
   落库加密；取值顺序 `-Dsaas.secret.key` → `SAAS_SECRET_KEY` → `HA_TOKEN_KEY` → `mybatis-plus.encryptor.password`）。
   v1.2.2 起基础 `application.yaml` 与 `application-prod.yaml` 的 `mybatis-plus.encryptor.password` 均为 `${MYBATIS_ENCRYPTOR_PASSWORD:}`（fail-closed，不再保留上游默认口令）；本地演示栈由 `deploy/local/up.sh` 在 gitignored 的 `.env.local` 自动生成随机 `SAAS_SECRET_KEY`（旧 `.env.local` 缺键时自动补齐）。`MYBATIS_ENCRYPTOR_PASSWORD`、`API_ENCRYPT_ENABLE` / `API_ENCRYPT_REQUEST_KEY` / `API_ENCRYPT_RESPONSE_KEY` 的用途、fail-closed 默认值与轮换影响见 `deploy/prod/README.md`「密钥与轮换说明」，此处不再重复。
4. **后端**：JDK 25 运行 `yudao-server.jar`，按内存预算设置 `-Xms/-Xmx/-XX:MaxMetaspaceSize`；建议 4 核 8G（JVM ≤ 1G），2 核 4G 可跑演示。
5. **前端**：`frontend/admin` 执行 `pnpm build:prod` 得到 `dist-prod`，`apps/diagnosis` 构建 `dist`；`apps/promo` 为纯静态目录；
   由 nginx 托管并对 `/admin-api/` 反向代理（模板已含 SPA 回退、`/diagnosis/` 与 `/promo/` 子路径、gzip、静态缓存）。
6. **HTTPS 与 nginx**：`deploy/prod/nginx.prod.conf.template` 已开启 80→443 跳转、TLS1.2/1.3、安全响应头、`client_max_body_size 64m`；
   证书放 `deploy/prod/certs/`，域名写 `SERVER_NAME`；自签仅用于内网验证。
7. **账号安全**：首次登录立即修改 `admin / admin123` 口令；为使用者创建独立账号与角色，避免共用超级管理员。
8. **备份**：`bash deploy/prod/backup.sh` 每日定时执行（`pg_dump` + `data/` 打包，自动清理过期备份），备份文件权限 600 并同步异地；
   恢复演练在临时容器 / 临时库 / 独立端口 / 独立卷上进行（校验 241 张表与核心查询、事后清理），步骤见 `deploy/prod/README.md`「隔离恢复演练」，不要直接在生产库上演练。
9. **监控**：关注后端 ERROR 日志、JVM 内存、磁盘占用与容器存活（`docker compose ... ps` 健康检查）；升级后跑一遍 `scripts/verify-schema.py`。
10. **可选：A 侧 AI 工作台对接位（v1.2.0 B-1，v1.2.3 对接口径）**：默认关闭，不配置时方案页不显示「AI 生成」，其余功能不变。需要开启时在 `deploy/prod/.env` 填写 `AISERVICE_BASE_URL`（A 的 API 地址）、`AISERVICE_API_KEY`（A 的服务账号机器 Key/JWT，建议具备 `order:write`、`content:generate`、`content:read`）、可选 `AISERVICE_WEB_BASE_URL`（A 的 Web 地址，用于跳转查看方案）；`docker-compose.yml` 已透传这三个变量。B 侧只通过 HTTP 调 A 的 `orders/intake` → `orders/{id}/draft-plan`，结果回填 `plan_main.ai_ext_plan_id / ai_cover_url / ai_synced_at`，不写回 A 数据库；验证联通性可调用 `GET /admin-api/saas/plan/ai/status`（需 `saas:plan:query`）确认 `enabled=true`。
    - **A 侧契约边界（只读核对）**：A `POST /api/orders/intake` 的 `source` 为自由字符串、无枚举白名单，非空即建档，B 的 `source=oss` 可正常建档；A `draft-plan` 同步返回 `orderId / planId / status / deduped`，`status=ready` 口径一致（生成中返回 `generating`、B 不落库可重试不重复出方案；A 出稿同步等待 LLM，默认 60s 超时可按需调大 `AISERVICE_TIMEOUT_SECONDS`）。A 草稿（未发布）没有公开封面 URL（`GET /api/plans/{id}` 无 `coverUrl`、页面为纯文本结构、分享侧草稿 404），因此 B 的 `plan_main.ai_cover_url` 为空属正常，管理端结果对话框仅在存在封面时渲染图片、无破图。`aiWebUrl`（`{AISERVICE_WEB_BASE_URL}/plan?id=<id>&source=oss`）指向 A 的**工作台内部路由**，需要 A 登录态与对应权限，不是客户公开分享链接（`source` 参数当前被 A 忽略、无害）；如需客户查看，应在 A 发布方案后使用其分享链接。

11. **生产日志滚动与反向代理端口（v1.2.3）**：`logback-spring.xml` 的 `maxFileSize / maxHistory / totalSizeCap` 支持 `LOG_ROLLING_MAX_FILE_SIZE` / `LOG_ROLLING_MAX_HISTORY` / `LOG_ROLLING_TOTAL_SIZE_CAP` 环境变量覆盖，**默认严格保持 10MB / 7 天 / 300MB**；`deploy/.env.example` 已给出注释示例，`docker-compose.yml` 仅在显式设置时透传。`nginx.prod.conf.template` 按 `HTTPS_PORT`（compose 透传，默认 443）生成 HTTP→HTTPS 301 的 `Location`：非标端口保留 `:端口`，标准 443 不输出 `:443`。正式证书的签发、续期、替换与权限检查步骤见 `deploy/prod/README.md`「正式 HTTPS 证书」一节（自签证书仅用于内网/隔离测试，不用于正式上线）。

## 本地离线 ASR（对接 digital-human-corpus）

平台内置 ASR 能力为「OpenAI 兼容协议」：请求 `POST {接口地址}/audio/transcriptions`（multipart：`file`、`model`、`response_format`、`language`），
Bearer 鉴权；探活 `GET {接口地址}/health`。因此可直接对接独立的 `digital-human-corpus` 语料/听写服务（**≥ 0.0.27**，该版本新增
`/v1/audio/transcriptions` 与健康检查），无需公网大模型服务。

| 项 | 取值 |
|---|---|
| 管理端入口 | 「Agent 授权 → 大模型配置 → AI 能力配置 → 语音转写（ASR）」 |
| 服务商 | 「数字人语料服务（本地）」 |
| 接口地址 | `https://<语料服务主机>:8766/v1`（0.0.27 默认自签 HTTPS；若自建反代走 HTTP 可改 `http://...:8766/v1`） |
| API Key | 语料服务的 Token（其 `TOKEN` 为空时可留空，表示放行） |
| 模型 | 留空或 `sensevoice` / `funasr`（含 `final` 字样时走更高质量档） |
| 附加配置 | 访问同机自签 HTTPS（如 `https://host.docker.internal:8766/v1`）时填 `{"insecureTls": true}`，仅对显式勾选该开关的 ASR 探活与转写请求跳过证书/主机名校验；公网 CA 证书不要填 |

部署要点：

- 语料服务需先下载并放置语音模型（见其 `server/README.md`）；非 16k 单声道 WAV 会自动转码，宿主机需有 `ffmpeg` 或 macOS `afconvert`；
- 单文件上限 30MB，超限返回 413；识别失败返回 502 并把 `{"detail": "..."}` 透传到管理端；
- 语料服务与平台后端容器网络需互通：同机部署可直接用 `http://host.docker.internal:8766/v1`（Docker Desktop）或宿主内网 IP；
  跨机部署请让语料服务只监听内网地址，勿直接暴露公网；
- 平台侧配置本身保存在数据库加密字段中，检查清单同大模型配置（见管理端 AI 能力配置页顶部提示）；
- 转写入口：① 管理端接待工作台（URL 或上传音频文件）；② 门店手机采集页 `https://<平台域名>/capture/`（`POST /admin-api/saas/customer/reception/transcribe/upload`，multipart `receptionId` + `file`，≤20MB，音频只在后端内存转发不落盘）；手机麦克风需 HTTPS（非 localhost 的 HTTP 页面会提示改用选文件）；
- 快速自检：`curl -sk --noproxy '*' https://127.0.0.1:8766/v1/health`，`curl -sk -X POST https://127.0.0.1:8766/v1/audio/transcriptions -H "Authorization: Bearer <TOKEN>" -F "model=sensevoice" -F "file=@test.wav"`。
