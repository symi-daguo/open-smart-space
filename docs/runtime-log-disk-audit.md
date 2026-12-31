# 运行态 / 内存 / 日志 / 磁盘写入审计报告

> 审计方式：只读采样（`docker stats`、`docker logs`、`docker inspect`、容器内 `du`/`ls`），采样期间未修改仓库文件、未执行 git add/commit/push/tag、未重启本地持久化数据；采样完成后按本文 §6 修复 prod 日志落点与内存上限（v1.2.1），并在 §8 记录修复后复核结果。
> 审计对象：本地栈四服务 `oss-local-server`（后端）、`oss-local-postgres`、`oss-local-redis`、`oss-local-nginx`。
> 脱敏处理：不含主机绝对路径、口令、租户/客户身份信息。

## 1. 环境与时段

- 主机：本地 macOS + Docker Desktop；后端镜像 `eclipse-temurin:25-jre`（Java 25.0.5.1），PostgreSQL `pgvector:pg18`，Redis `8.2-alpine`，nginx `1.29-alpine`。
- 框架版本：Spring Boot 4.1.2，logback 1.5.38，slf4j 2.0.20（均取自构建产物内 `BOOT-INF/lib`）。
- 采样时段（CST，UTC+8）：
  - 窗口 A：12:13:41 → 12:15:42（约 101 s，活跃段：浏览器页面浏览 + 接口验收请求）。
  - 窗口 B：12:17:51 → 12:19:21（约 90 s，近空闲段，仅少量残留请求）。
  - 复核：12:20–12:24。
- 过程中观察到一次**外部触发的后端容器重建**（12:20:05 起，`RestartCount=0`，容器被重新创建而非策略重启）；Postgres / Redis / Nginx 未重启。重建前后数据已分别记录，结论不受影响。本次审计未发起任何重启。

## 2. 采样命令（只读）

```bash
# 资源与日志驱动基线
docker inspect <c> --format '{{.State.StartedAt}} {{.HostConfig.LogConfig.Type}} {{.HostConfig.LogConfig.Config}} {{.HostConfig.Memory}} {{.LogPath}}'
docker inspect --size <c> --format '{{.SizeRw}} {{.SizeRootFs}}'

# 连续采样（每 10 s 一次，--no-stream）
docker stats --no-stream --format '{{.Name}}|{{.CPUPerc}}|{{.MemUsage}}|{{.MemPerc}}|{{.PIDs}}|{{.NetIO}}|{{.BlockIO}}' <4 个容器>

# 日志体量与级别
docker logs <c> | wc -lc
docker logs <c> | grep -oE '\b(INFO|WARN|ERROR|DEBUG)\b' | sort | uniq -c

# 容器内可写层 / 临时目录 / 落盘目录
docker exec <c> sh -c 'du -sh /tmp /app/data; ls -la /app/logs 2>/dev/null'

# 数据卷体量
docker volume ls | grep oss
docker run --rm -v <volume>:/v alpine du -sh /v
```

## 3. 配置基线（取自仓库，实测核对一致）

### 3.1 本地栈（`deploy/local/compose.local.yml`）

| 服务 | 内存上限 | 日志驱动 | 日志轮转（compose 硬上限） | 健康检查 |
|---|---|---|---|---|
| saas-server | 2 GiB | `local` | max-size 10m × max-file 2 | TCP 探 48080，interval 10s |
| postgres | 512 MiB | `local` | 10m × 2 | `pg_isready`，interval 5s |
| redis | 192 MiB | `local` | 10m × 2 | `redis-cli ping`，interval 5s |
| nginx | 64 MiB | `local` | 10m × 2 | 无 |

- 后端 JVM 参数（容器环境变量实测一致）：`-Xms256m -Xmx640m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=96m -XX:MaxDirectMemorySize=128m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError`。
- 本地配置 `application-local.yaml` 显式 `logging.config: file:/app/config/logback-local.xml`；该 XML **只有 ConsoleAppender**，不落容器文件。实测容器内无 `/app/logs`、无任何 `*.log` / `*UNDEFINED*` 文件（见 §5）。
- 数据落盘：`./data/space-packages` 绑定挂载到 `/app/data/space-packages`；PG 数据在命名卷，Redis 关闭持久化（`appendonly no`、`save ""`、`maxmemory 128mb`、`allkeys-lru`）。

### 3.2 生产栈（`deploy/prod/docker-compose.yml`、`config/application-prod.yaml`）

| 项 | 现状 |
|---|---|
| 日志驱动 | `json-file`，max-size 50m × max-file 5（四服务共用 `x-logging`） |
| 后端内存上限 | **compose 未设置 `mem_limit`**（无 cgroup 内存上限） |
| 后端 JVM 参数 | `-Xms512m -Xmx1024m -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=128m -XX:MaxDirectMemorySize=256m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError` |
| 日志文件名/目录 | `application-prod.yaml` 与 jar 内置 `application.yaml` **均未配置** `logging.file.name` / `logging.file.path` / `logging.config` |
| 后端挂载 | `./config`（只读）、`./data/uploads`、`./data/space-packages`；**无日志目录挂载** |
| 后端文件 Appender | jar 内置 `logback-spring.xml` 始终挂载 `ASYNC(queueSize=512, discardingThreshold=0) → FILE`，`maxHistory=7`、`maxFileSize=10MB`、`totalSizeCap=300MB` |

## 4. 实测资源数值

### 4.1 窗口 A（活跃段，10 次采样 / 101 s）

| 容器 | CPU 平均 / 峰值 | 内存平均 / 峰值 | 内存占上限 | PIDs 平均 / 峰值 |
|---|---|---|---|---|
| oss-local-server | 5.02% / 28.28% | 1239.4 / 1243.1 MiB | 60.5% / 60.7% | 80 / 83 |
| oss-local-postgres | 1.30% / 7.16% | 66.5 / 69.5 MiB | 13.0% / 13.6% | 14 / 14 |
| oss-local-redis | 1.43% / 2.61% | 68.1 / 69.0 MiB | 35.5% / 35.9% | 6 / 6 |
| oss-local-nginx | 0.60% / 2.02% | 10.3 / 11.5 MiB | 16.1% / 17.9% | 11 / 11 |

### 4.2 窗口 B（近空闲段，9 次采样 / 90 s）

| 容器 | CPU 平均 / 峰值 | 内存平均 / 峰值 | 内存占上限 | PIDs 平均 / 峰值 |
|---|---|---|---|---|
| oss-local-server | 1.07% / 2.28% | 1253.4 / 1255.4 MiB | 61.2% / 61.2% | 80 / 82 |
| oss-local-postgres | 0.46% / 4.03% | 67.4 / 68.8 MiB | 13.2% / 13.6% | 14 / 14 |
| oss-local-redis | 1.02% / 1.91% | 68.1 / 68.6 MiB | 35.4% / 35.6% | 6 / 6 |
| oss-local-nginx | 0.00% / 0.04% | 9.8 / 10.5 MiB | 15.4% / 17.9% | 11 / 11 |

### 4.3 内存余量评估（本地实测）

| 容器 | 上限 | 实测 RSS（近空闲） | 余量 | 评估 |
|---|---|---|---|---|
| server | 2048 MiB | ~1.22–1.25 GiB | ~0.78–0.81 GiB（约 39–40% 空闲） | 与 compose 注释估算的峰值 ~1.18 GiB 基本吻合，留有余量；GC/直接内存再涨约 0.4 GiB 才会触限 |
| postgres | 512 MiB | 60–69 MiB | ~443 MiB | 充裕 |
| redis | 192 MiB | 67.5–69 MiB | ~123 MiB；内部 `maxmemory 128mb` | 充裕，数据超限时按 `allkeys-lru` 淘汰 |
| nginx | 64 MiB | 9.6–11.5 MiB | ~53 MiB | 充裕 |

### 4.4 窗口内日志 / 可写层增量

| 项 | 窗口 A（101 s） | 窗口 B（90 s） |
|---|---|---|
| server 日志增量 | +436 行 / +88,258 B | +60 行 / +11,904 B |
| nginx 日志增量 | +288 行 / +81,762 B | +42 行 / +11,237 B |
| postgres 日志增量 | 0 | 0 |
| redis 日志增量 | 0 | 0 |
| server 可写层 SizeRw | 12,894,280 B（前后不变） | 12,894,280 B（前后不变） |
| postgres / redis / nginx 可写层 | 68 B / 0 B / 2 B（不变） | 68 B / 0 B / 2 B（不变） |
| server `/tmp`、`/app/data` | 13 MiB / 12 MiB（不变） | 13 MiB / 12 MiB（不变） |

> 结论：两个窗口内可写层与落盘目录**零增长**；日志增量与请求量线性对应（活跃段约 2.85 请求/s，近空闲段约 0.47 请求/s），未观测到后台循环任务刷屏导致的磁盘/日志异常增长。

### 4.5 保留日志体量与落盘目录（采样结束时）

| 容器 | 保留日志行数 | 保留日志字节（`docker logs | wc -c` 代理值） | 容器内文件落盘 |
|---|---|---|---|
| server | 126（重建后新日志） | 27,016 B | 无 `/app/logs`，无文件 Appender 落盘 |
| postgres | 1,680 | 232,479 B | 数据在命名卷；stdout 交 local 驱动 |
| redis | 919 | 75,060 B | `/data` 卷为空（关闭持久化） |
| nginx | 13,797 | 3,476,994 B | stdout 交 local 驱动 |

- 命名卷：当前 `open-smart-space-local_oss-pg-data` ≈ 105.7 MiB；`open-smart-space-local_oss-redis-data` ≈ 4 KiB。
- 宿主绑定目录：`deploy/local/data/space-packages` ≈ 12 MiB。
- 整机 Docker 占用：镜像 15.9 GiB（可回收 2.13 GiB）、容器可写层 115 MB、本地卷 3.515 GiB（可回收 2.278 GiB）；宿主磁盘 265 GiB 可用。

## 5. 日志内容审计

### 5.1 后端（server）

- 重建前累计：935 INFO / 3 WARN / 2 ERROR；重建后新日志：INFO 为主，1–2 WARN、3 ERROR（均为瞬时请求触发）。
- 既有 WARN / ERROR 归类：
  - `TenantSecurityWebFilter` ERROR「未传递租户编号」：MCP / 登录类请求未带头，属接入侧调用问题，非后台循环。
  - `GlobalExceptionHandler` WARN：AI 草稿接口在未配置 A 侧服务时抛业务异常、资源未找到；与当前「AI 对接位默认关闭」状态一致。
  - Hibernate Validator WARN：`@Valid` 标注在 `List` 容器上的弃用提示，一次启动一次，不刷屏。
- 访问日志：`ApiAccessLogInterceptor` 每个请求打 `preHandle`（:55）+ `afterCompletion`（:80）两行 INFO；窗口 A 的 472 行拦截器日志 ≈ 236 个请求 × 2 行，与 nginx 请求数对应。
- 定时任务 / 健康检查：
  - 本地 profile `spring.quartz.auto-startup=false`，启动日志确认「定时任务已禁用」。
  - Spring `@Scheduled` 任务（场景触发 30s、告警扫描 60s、评分自动关闭 15s、Redis 待发消息 35s、流消息清理每小时、每日提醒 8:00）在成功路径**不打 INFO**；日志中未见任何任务类重复行。
  - Docker 健康检查为 TCP 探测 / `pg_isready` / `redis-cli ping`，不产生应用 HTTP 访问日志。

### 5.2 PostgreSQL

- 保留日志 1,680 行，其中 359 条 `ERROR:`；全部集中在验收/脚本操作时段（12-28、当日 11:49–12:11），空闲段零新增。
- 错误类别（非日志刷屏，属库表与代码漂移）：
  - 列缺失：`tool_code`、`module`、`name`、`mobile`、`progress` 等；
  - 类型不匹配：`boolean = integer` 缺隐式转换；
  - 约束冲突：`uk_edu_score_record`、`uk_mkt_game_user` 重复键；`plan_share_receipt.creator` 非空违规；
  - 个别 SQL 引号未闭合。
- 启动后无常驻错误；健康检查 `pg_isready` 不写错误日志。

### 5.3 Redis

- 启动横幅 + 模块加载（ReJSON / search / timeseries / bf）后即安静；运行期无 warning / denied / failed。`grep error` 命中的均为 `bf-error-rate` 配置行，非错误。

### 5.4 Nginx

- 状态码分布：200 12,362；304 335；499 75；502 21；401 5；400 3；404 2；301 1。
- 高频路径：品牌配置、权限信息、模块清单、未读消息数、静态资源（`/sw.js`、logo、favicon、manifest）等；未读消息前端轮询间隔 **2 分钟**（`Message.vue` `setInterval(1000*60*2)`），其余高频项来自页面跳转重复拉取，不是后台循环。
- 502 / 401 / 499 集中在历史验收时段（后端重启、未授权 MCP 调用、客户端断开），空闲段无新增。

## 6. 检出问题与处理

> §6.1 与 §6.2 已在 v1.2.1 修复并复核（见 §8）；§6.3–§6.5 为观察项。

### 6.1 【确认问题 · 生产】prod 未定义 `LOG_FILE`，文件 Appender 会在容器可写层生成 `LOG_FILE_IS_UNDEFINED` 文件

**证据链**

1. jar 内置 `logback-spring.xml` 无条件挂载 `ASYNC → FILE`，`<file>${LOG_FILE}</file>`、`<fileNamePattern>${LOG_FILE}.%d{yyyy-MM-dd}.%i.log</fileNamePattern>`。
2. `application-prod.yaml`、jar 内置 `application.yaml` 均未设置 `logging.file.name` / `logging.file.path` / `logging.config`；prod profile 不加载内置 `application-local.yaml`（其中才有 `logging.file.name`）。
3. 核对 Spring Boot 4.1.2 字节码：`LogFile.get(resolver)` 仅在 `logging.file.name` / `logging.file.path` 任一有值时返回非空，否则返回 `null`；`LoggingSystemProperties` 因此**不写入** `LOG_FILE` 系统属性。
4. 用产物内同版本 logback 1.5.38 + slf4j 2.0.20 做最小复现（等价 XML、`LOG_FILE` 未定义）：进程启动后在工作目录生成文件 **`LOG_FILE_IS_UNDEFINED`**（402 B，含全部 INFO/WARN/ERROR）；对照实验显式 `-DLOG_FILE=...` 时文件落到指定路径。
5. 生产容器工作目录为 `/app`，且 `./data/*` 只挂载了 uploads 与 space-packages；未定义文件会落在**容器可写层**（`/app/LOG_FILE_IS_UNDEFINED`，滚动后为 `LOG_FILE_IS_UNDEFINED.<日期>.<序号>.log`）。

**影响**

- 文件名不可读、落点不在备份目录；容器重建/删除即丢失文件日志，无法按天追溯。
- 滚动上限（10MB/文件、7 天、300MB）仍对这组未命名文件生效，但受限于可写层；`docker inspect --size` 可见该层增长，且不在 `backup.sh` 打包范围内。
- stdout 同时被 json-file 50m×5 收集，等于双写；未命名文件这一路没有目录/挂载/备份保障。

**已采用的修复（方案 A，v1.2.1）**

- **方案 A（保留文件日志，推荐，已采用）**
  1. `deploy/prod/config/application-prod.yaml` 增加 `logging.file.name: /app/logs/yudao-server.log`（显式注入 `LOG_FILE`，不再依赖未定义属性）。
  2. `deploy/prod/docker-compose.yml` 后端服务增加挂载 `./logs:/app/logs`；日志目录独立于 `data/`，不进入 `backup.sh` 的业务数据归档。
  3. 滚动策略沿用内置 `maxHistory=7 / maxFileSize=10MB / totalSizeCap=300MB`；控制台输出仍由 `json-file` 50m×5 收集。
  4. 修复后复核见 §8。

### 6.2 【已修复 · 生产】prod 四服务均未设置 `mem_limit`

- 现状：`deploy/prod/docker-compose.yml` 无 `mem_limit` / `mem_reservation`，cgroup 内存不封顶。后端 JVM 预算：堆 1024m + 元空间 256m + 代码缓存 128m + 直接内存 256m + native/线程栈约 150m，峰值约 1.8 GiB；未封顶时原生内存/直接内存失控会波及宿主。
- **已修复（v1.2.1）**：`deploy/prod/docker-compose.yml` 补 `mem_limit`：saas-server `2560m`（`JAVA_XMX=1024m` 时堆 + 元空间 + 代码缓存 + 直接内存 + 线程余量，建议调整 Xmx 时保持 `mem_limit ≥ Xmx + 1.5 GiB`）、postgres `1536m`、redis `512m`、nginx `128m`；`docker compose config` 解析通过，四个服务上限实际渲染。

### 6.3 【已修复 · 本地】后端 `/tmp` 残留约 12.85 MiB 临时文件（v1.2.2 定位根因并修复）

- 两次容器启动后 `/tmp` 均出现一个同尺寸（12,853,412 B）`+~JF<随机>.tmp`，由 PID 1（java）持有 fd；容器重建后随可写层清除、下次启动再次出现。
- **根因更正（v1.2.2 实测）**：该文件不是 multipart 上传残留，而是上游图形验证码服务在启动时调用 `Font.createFont(InputStream)` 加载内置 `WenQuanZhengHei.ttf` 字体，JDK 将字体流拷贝到临时目录生成的 `+~JF*.tmp` 缓存（文件 MD5 与 jar 内字体一致）。即使 `yudao.captcha.enable=false`，只要上游服务 Bean 被构造就会产生该文件。
- **修复（v1.2.2）**：新增 `DisabledCaptchaService` 并在 `YudaoCaptchaConfiguration` 中以 `@ConditionalOnProperty(name="yudao.captcha.enable", havingValue="false", matchIfMissing=true)` 装配占位 Bean；验证码关闭（默认）时不再构造字体加载服务，开启验证码时仍由上游服务生效。修复后 `oss-local-server` 容器 `/tmp` 约 68 KB、无 `+~JF*` 文件、无 fd 指向 `/tmp`；真实上传 1×1 PNG 与连续验证码接口调用后不增长、无残留。

### 6.4 【观察 · 本地库表】PostgreSQL 359 条错误属代码/库表漂移，非日志问题

- 列缺失、类型不匹配、非空约束、重复键等错误集中在验收脚本触发的接口上；建议按 §5.2 清单对齐实体与迁移脚本（迁移均有 `to_regclass` / `IF NOT EXISTS` 守卫，补列时同样走增量迁移）。

### 6.5 【家务项 · 本地】旧项目名残留空卷

- 存在上一代 compose 项目名的空卷（`oss-local_oss-pg-data`、`oss-local_oss-redis-data`，均 ≈ 4 KiB）；当前容器使用 `open-smart-space-local_*` 卷。确认无旧栈引用后可由人工回收，本次审计未删除任何数据卷。

## 7. 复核结论

- 本地栈：日志驱动 `local` 10m×2 配置与 `docker inspect` 实测一致；后端按设计仅控制台输出，容器内无文件日志；两个采样窗口内可写层、`/tmp`、`/app/data` 零增长；内存余量充足；未发现定时任务 / 健康检查刷屏。
- 生产栈：日志驱动 json-file 50m×5 配置就位，但 **FILE Appender 落点未定义（`LOG_FILE_IS_UNDEFINED`）** 为已确认问题，最小修复见 §6.1 方案 A；另建议补 `mem_limit`（§6.2）。
- 未决项：生产环境未实际拉起本栈，§6.1 的文件落点结论来自配置核对 + 同版本 logback 最小复现；上线修复后建议在生产容器内 `ls /app/data/logs` 与宿主目录双向复核一次。


## 8. v1.2.1 修复后复核

- **prod 文件日志落点复核**：用当前构建产物 `yudao-server.jar` + `deploy/prod/config` 只读挂载、在无数据库网络的临时容器内以 `prod` profile 启动 20 s（挂载临时日志目录到 `/app/logs`，`JAVA_OPTS` 仅给 `-Xmx256m` 以缩短启动验证）：
  - 临时日志目录内生成 `yudao-server.log`（34,539 B，包含启动日志全文），未生成 `LOG_FILE_IS_UNDEFINED` 文件（stdout 中命中 0 次）；
  - 临时容器、临时目录与 stdout 日志在复核后已删除。
- **prod compose 渲染复核**：以占位环境变量执行 `docker compose -f deploy/prod/docker-compose.yml config`（退出码 0），确认四个服务 `logging` 均为 `json-file` + `max-size: 50m` + `max-file: 5`，`mem_limit` 分别为 2,684,354,560 / 1,610,612,736 / 536,870,912 / 134,217,728 字节，saas-server 挂载目标包含 `/app/logs`。
- **滚动上限**：`backend/yudao-server/src/main/resources/logback-spring.xml` 未改动，`maxFileSize=10MB`、`maxHistory=7`、`totalSizeCap=300MB` 随 `LOG_FILE` 生效；本地 `logback-local.xml` 仍仅控制台，docker `local` 驱动 10m×2 不变；本次复测未观察到额外落盘。
- **仍未实际拉起完整生产栈**：生产容器的健康检查、数据库连接与真实请求日志需在生产/预发部署后确认；上线后建议执行 `docker exec oss-prod-server ls -lh /app/logs` 与宿主 `deploy/prod/logs/` 双向复核一次。


## 9. v1.2.2 生产完整栈实测与本地复核

> §7 / §8 记录的是 v1.2.1 阶段「未实际拉起完整生产栈」的局限；v1.2.2 已在隔离临时副本中实际拉起完整生产栈，结果如下。

### 9.1 生产完整栈隔离实测（真实启动四服务）

- **环境**：v1.2.2 构建产物（后端 jar、admin `dist-prod`、diagnosis `dist`、promo 静态目录）+ `deploy/prod` 模板；独立临时副本、随机口令（仅存于临时 `.env`，验收后删除）、自签证书（覆盖 127.0.0.1/localhost）、备用端口 HTTP 18088 / HTTPS 18443；不触碰本地 28081 栈或线上服务。
- **栈与数据库**：`init-db.sh` 成功，public 基表 **241** 张；postgres / redis / saas-server / nginx 四服务均 healthy；后端 prod profile 启动约 20–25 s（两轮启动）。
- **接口**：经 nginx HTTPS，`GET /` → 200（标题「智能空间平台」）；`POST /admin-api/system/auth/login` → 200 `code=0`；`GET /admin-api/system/auth/get-permission-info`（有效 token）→ 200 `code=0` `super_admin`，无效 token → `code=401`；`GET /admin-api/saas/brand/get` → 200 `code=0`（中性品牌）；`/diagnosis/`、`/promo/` → 200；`/v3/api-docs`、`/doc.html`、`/swagger-ui/**`、`/swagger-resources`、`/webjars`、`/actuator/**`、`/druid/` 在 nginx 边缘与直连后端 48080 均为 404。
- **资源上限与日志驱动（`docker inspect`）**：`HostConfig.Memory` 实际值 = 2,684,354,560 B（server 2560 MiB）/ 1,610,612,736 B（postgres 1536 MiB）/ 536,870,912 B（redis 512 MiB）/ 134,217,728 B（nginx 128 MiB）；四容器 `LogConfig.Type=json-file`、`max-size=50m`、`max-file=5`。空闲 RSS：server 1.301 GiB、postgres 70.4 MiB、redis 67.6 MiB、nginx 12.1 MiB；无 OOM / 异常重启。
- **日志落点与增长**：容器内 `/app/logs/yudao-server.log` 与宿主 `./logs` 挂载同步（25,016 B，MD5 一致，含启动与请求日志）；容器内与宿主 `LOG_FILE_IS_UNDEFINED*` 均为 **0**；空闲约 100 s 文件日志增量 0、ERROR 0，WARN 14 条均为启动期框架 `BeanPostProcessorChecker` 提示；无定时任务 / 健康检查刷屏。可写层：nginx 3.9 KB、server 32.8 KB、redis 0、postgres 68 B，无膨胀。
- **清理**：`down -v --remove-orphans` 后无 `oss-prod-*` 容器 / 网络 / 卷残留，端口释放，临时目录（含 `.env`、证书、data、logs、脚本）整棵删除；仓库工作区无新增文件。
- **局限 / 观察**：10MB 切档、7 天与 300MB 回收属运行期滚动行为，空闲实测未触发切档；非标端口下 HTTP→HTTPS 301 跳转未保留自定义端口，生产 80/443 不受影响；生产需正式证书并在长稳/压测中复核后端 RSS 余量与切档回收。

### 9.2 本地 `/tmp` 残留修复复核与本地栈

- `+~JF<随机>.tmp` 根因是上游验证码服务启动时加载内置 TTF 字体由 JDK 产生的字体缓存（MD5 与 jar 内字体一致），非 multipart 残留；新增 `DisabledCaptchaService` 在验证码关闭（默认）时装配 no-op Bean，开启验证码时仍走上游服务。
- 复核：`oss-local-server` 容器 `/tmp` 由修复前约 13 MB / 1 个 12.85 MB 字体缓存降为约 **68 KB**，无 `+~JF*` 文件、无 PID 1 fd 指向 `/tmp`；真实上传 1×1 PNG 与连续验证码接口调用后不增长、无残留。
- `bash deploy/local/verify.sh` 全项 PASS：四容器 healthy；server 1.171 GiB / 2 GiB、postgres 55.27 / 512 MiB、redis 11.61 / 192 MiB、nginx 10.54 / 64 MiB；近 5 分钟后端 ERROR **0** 行；241 表、schema 0 diff、登录 / 品牌 / 内容门禁通过。
- 本地演示库清理并复核基线：客户 7 / 接待 6 / 需求确认单 3 / 方案 5 / 项目 5 / 售后工单 11 / 活跃 API Key 1 / `agent_tool` 0 / `agent_audit` 0 / 会话 0 / 消息 0 / `plan_main.ai_*` 非空 0。说明：演示「严重告警 → 售后工单」规则在后端运行时会按周期自动生成演示工单，本轮清理 6 条自动新增的演示工单（AS202612310004–0009）后恢复 11 条基线；后续本地栈持续运行时数量可能再次缓慢增长，属演示联动行为而非验收残留。

### 9.3 产品缺封面兜底复核

- `/product/product` 列表的 16 个产品 `image_url` 均为空；页面渲染 16 个占位图标（`pointIconKey` 图标或 `ep:picture` 空态图标），可见 `<img>` 元素 0 个、破图 0、图片资源 4xx/5xx 0；无外部图片依赖、无新依赖，UI 正常。该观察项关闭，无需代码改动。

## 10. v1.2.3 生产日志滚动、非标端口 301、验证码开启路径与交互复核

### 10.1 生产日志滚动阈值可覆盖与隔离实测

- `backend/yudao-server/src/main/resources/logback-spring.xml`：`maxFileSize / maxHistory / totalSizeCap` 改由 `<springProperty>` 读取 `LOG_ROLLING_MAX_FILE_SIZE / LOG_ROLLING_MAX_HISTORY / LOG_ROLLING_TOTAL_SIZE_CAP`，内联 `:-默认值` 双保险；未设置时严格保持 **10MB / 7 / 300MB**。`logback-local.xml` 仅 Console，不受影响。
- `deploy/prod/docker-compose.yml`：saas-server 的 `environment` 改为列表形式，三个日志阈值变量仅在 `.env` 显式设置时透传（未设置容器内无该变量）；`deploy/.env.example` 补充注释与取值建议（`totalSizeCap` 应大于 `maxHistory × maxFileSize`）。
- 隔离实测（`/tmp` 生产 compose 副本，项目 `oss-prod-test`，端口 HTTP 18088 / HTTPS 18443，自签证书、临时随机口令，不触碰本地演示栈）：
  - 小阈值 `5KB / 5 / 15KB`：切档文件 `yudao-server.log.<日期>.0.log` / `.1.log` 真实生成，归档总量稳定 **10,308 B ≤ 15KB**（仅保留最新两份）；无 `LOG_FILE_IS_UNDEFINED*`，容器与宿主日志 MD5 一致。
  - 小阈值 `5KB / 3 / 100KB`：两轮 1000 次请求累计触发 **37 次切档**（索引 0–36），归档保留 19 份 **97,940 B ≈ 95.8 KiB ≤ 100KB**，最旧索引 0–17 被总量上限回收。
  - 默认策略核对：不传 `LOG_ROLLING_*` 时容器无该组变量，解包 jar 内 `logback-spring.xml` 确认默认 10MB / 7 / 300MB，prod profile 启动 healthy。
  - 语义与局限：logback `maxHistory` 按周期（天）裁剪，同日份数 / 总量由 `totalSizeCap` 约束；短周期隔离演练无法跨天，`maxHistory` 跨天裁剪、长稳与真实大日志量回收需后续环境复测。

### 10.2 非标端口 301 修复与实测

- `deploy/prod/nginx.prod.conf.template`：80 端口 server 块按 `HTTPS_PORT` 生成后缀（`443` 为空，其他端口为 `:$edge_https_port`），`return 301 https://$host$edge_https_suffix$request_uri;`；`docker-compose.yml` nginx 服务透传 `HTTPS_PORT: ${HTTPS_PORT:-443}`。
- 实测：非标端口 `HTTP 18088 → 301 Location: https://127.0.0.1:18443/`，深链 `/some/deep/path?foo=bar&baz=1` 查询串完整保留，`Host: demo.example.com` → `https://demo.example.com:18443/`；标准 443 分支用独立临时 nginx（`HTTPS_PORT=443`，宿主高位 18089 / 18444，不占用本机 80 / 443）得到 `301 Location: https://127.0.0.1/`，不出现 `:443`；HTTPS 首页 / 品牌接口 / `/diagnosis/` / `/promo/` 均 200，`nginx -t` 通过。临时栈与容器 / 网络 / 卷 / 目录已全部清理。

### 10.3 验证码开启路径实测与已知边界

- 现状：`compose.local.yml` 未透传验证码开关，`application-local.yaml` / jar 默认 `yudao.captcha.enable=false`。用临时覆盖文件注入 `YUDAO_CAPTCHA_ENABLE=true` / `CAPTCHA_ENABLE=true` 重建本地 server 实测（验后删除覆盖文件并恢复默认）。
- 开启态：`POST /admin-api/system/captcha/get` 返回 `repCode=0000, success=true`，`repData` 的 `token`（32 字符）、`originalImageBase64`（19,596 字符）、`jigsawImageBase64`（2,252 字符）、`secretKey`（16 字符）均非空；关闭态四字段均为 null 占位。登录缺验证码 `code=400`（验证码不能为空），伪造验证码 `code=1002000004`（验证码不正确 / 已失效）；`/captcha/check` 明文 `pointJson` 返回 `repCode=0001`，错误坐标返回 `repCode=6111`（验证失败）。未做 OCR / 图形识别，未自动化跑通滑块正确坐标登录。
- 已知边界：开启态启动后 anji `AbstractCaptchaService.init()` 无条件 `loadWaterMarkFont()`，JDK 持有长生命周期 Font，在 `/tmp` 生成并保持 1 个 `+~JF*.tmp` 字体缓存（实测 12,853,412 B，fd 32 持有，只创建一次不随请求增长）；无安全消除手段，仅作为 opt-in 开启验证码的常驻内存 / 临时文件成本记录。默认关闭态（无临时覆盖）`captcha/get` 全 null、登录 `code=0`、容器 `/tmp` 约 68 KB 无 `+~JF*`。

### 10.4 测试 schema 修复、交互缺陷修复与最终复核

- `backend/yudao-module-system/src/test/resources/sql/create_tables.sql` 的 `system_oauth2_client` 补 `"user_id" bigint DEFAULT NULL`（对齐 init schema 与 `OAuth2ClientDO.userId`），仅测试资源改动、无生产代码改动；四模块真实结果：system 559 run / 0 failures / 0 errors / 8 skipped，infra 410 run / 0 failures / 0 errors / 13 skipped，saas 252 / 252，fms 295 / 295。
- 交互修复 1：`ImageManager.vue` 的 Vue 2 版 `vuedraggable` 2.24.3 在 Vue 3.5.47 下卡片不渲染；改为原生 HTML5 拖拽 + pointer 手柄拖拽后，真实无头浏览器实测 2 张临时图片 `.image-card` / `<img>` 正常渲染，拖动手柄发出 1 次 `PUT /product/image/sort` 且顺序持久化反转；临时图片行与文件行已清理。
- 交互修复 2：`TaskBoard.vue` 增加 `.touch-drag-handle` pointer 拖拽手柄（桌面原生 DnD 保留，`col-body` 暴露 `data-col-key`），390 触屏 CDP 拖动任务从「待处理」到「进行中」触发 1 次 `update-status`、列计数 `14/1/9 → 13/2/9`、0 console error / 0 pageerror / 0 横向溢出；验后通过接口恢复任务状态为 0。
- 最终本地栈：`VERSION` / pom / application.yaml `server-version` / 前端 package.json 统一 **1.2.3**，后端 jar 内 `server-version=1.2.3` 与 `logback-spring.xml` 环境变量占位确认；`deploy/local/verify.sh`、四模块测试、双前端构建与全部门禁结果见 `CHANGELOG.md` 1.2.3。
