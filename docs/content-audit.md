# 内容合规核对记录（v1.0.16）

> 适用范围：v1.0.16 全仓内容合规专项。目标：自有内容不写死具体日期（避免被误读为过期或技术栈陈旧），不出现第三方品牌侵权风险，不泄漏真实密钥与个人隐私。
> 复核方式：后端 saas、前端、文档 / 部署脚本、SQL / 配置 / 上游模块四条线并行逐板块核对，主责汇总复核；`scripts/check-content-hygiene.py` 作为可重复门禁。

## 1. 判定口径

| 类别 | 处理 |
|---|---|
| 代码注释 / 文档 / 页面文案中的历史日期（如「（某年某月）」标注） | 删除日期，改写为不含年月日的表述（「此前」「历史上」「某次排查」） |
| `@Schema(example)` / 注释示例 / 用户可见错误消息里的日期 | 改为格式占位 `yyyy-MM-dd`、`yyyy-MM-dd HH:mm:ss`、`yyyy-MM`，不写死年月日 |
| 演示占位单号 / 示例数据中的日期 | 改为 `yyyyMMdd` 格式占位或运行时相对日期 |
| MCP 协议版本标识（规范 `YYYY-MM-DD` 版本号） | 仅保留在协议协商代码内并注释说明「规范版本标识，非日期」；管理端页面、`workspace.guide`、README / AGENTS.md / docs 改为「自动协商 + 以 `server/discover` 的 `supportedVersions` 为准」，示例用占位或省略版本头 |
| 自有内容中的第三方品牌词（设备 / 厂商 / 平台） | 改为中性描述：智能音箱、语音助手 TTS、群机器人 Webhook、第三方网关、筒灯 7.5W、86 型智能开关三开等；entityId 同步中性化并全仓核对引用 |
| 上游 MIT 代码 / 上游必要互操作 | 保留并在报告中登记：上游云短信与 JustAuth 社交登录实现、上游配置键（`DINGTALK_V2`、`WECHAT_ENTERPRISE` 等）、上游 pom 注释、上游测试夹具；`NOTICE` / `THIRD-PARTY-NOTICES.md` 的 MIT 署名保留 |
| 保留项 | 版权年份（`© 2026`、`Copyright (C) 2026`）、`CHANGELOG.md` 发布记录、数据库审计列（`create_time` / `update_time`）与业务时间戳、产品版本号（如 Home Assistant `2026.x`）、开源项目与规范名（Home Assistant、Mosquitto、Node-RED、Matter、three.js、CC0 素材来源） |
| 脱敏 | 示例手机号掩码或占位（`138****0000`、`13800138000`）、示例口令 / 密钥统一 `CHANGE_ME` / 环境变量占位、示例地址统一 `127.0.0.1` 或文档保留段（`203.0.113.x`）；不出现真实密钥、令牌、客户隐私、内网地址 |

## 2. 逐板块核对结果

### 2.1 后端 saas 板块（controller / service / dal / resources）

| 板块 | 日期命中 | 品牌命中 | 处理结果 |
|---|---|---|---|
| customer 客户 | 有（导入模板示例、解析器错误消息、`@Schema`、字段服务注释） | 无 | 示例与错误消息改格式占位，注释去日期 |
| product 产品 | 有（注释） | 无 | 注释去日期 |
| plan 方案 | 有（文档 Service 注释） | 无 | 注释去日期 |
| contract 合同 | 有（PDF 文案示例） | 无 | 改 ISO 格式占位 |
| project 项目 | 有（开工 / 完工日 example） | 无 | 改 `yyyy-MM-dd` 占位 |
| purchase 采购 | 有（到货 / 需求日 example） | 无 | 改 `yyyy-MM-dd` 占位 |
| stock 库存 | 无 | 有（注释「涂鸦网关」） | 改「第三方网关」 |
| iot 设备 / 3D 空间 | 有（注释 / example） | 有（小爱 / xiaomi_miot / intelligent_speaker / 企业微信 / 小米 / Aqara / Yeelight） | 改中性描述；TTS 兜底默认值改 `tts` / `speak` / `message` |
| finance 财务 | 有（账期、收付款时间 example、错误消息） | 无 | 改格式占位 |
| stats 统计 | 有（日期 / 账期 / 月份 example、提醒任务注释） | 无 | 改格式占位 / 去日期；年份示例保留为占位 |
| edu 教务 | 有（上课日期、Service 历史时间） | 无 | 改格式占位 / 去日期 |
| agent | 有（日历 month、Mapper 注释、网关工具错误消息时间格式） | 无 | 改 `yyyy-MM` / `yyyy-MM-dd HH:mm:ss` 占位 |
| system 系统 | 有（授权到期时间 example） | 无 | 改格式占位 |
| screen 大屏 | 有（开启时间 example） | 无 | 改格式占位 |
| aftersale / kb / brand / pay / mkt / wanshifu / verify / scoring | 无 | 无（上游支付协议标识保留） | 复核通过，无需修改 |
| resources（清理脚本等） | 有（排查背景注释） | 无 | 去日期 |

### 2.2 前端（管理端 / 沉浸式 / apps / packages）

| 板块 | 日期命中 | 品牌命中 | 处理结果 |
|---|---|---|---|
| customer / purchase / stock / edu / contract / project | 有（页面注释、示例单号、示例活动名） | 无 | 注释去日期；示例单号改 `yyyyMMdd` 占位；示例名去年份 |
| plan（viewer / share / doc / designer / twin） | 有（注释、CSS、占位文案） | 有（TTS 占位、光学校准注释、Apple 触控建议、聊天软件注释） | 注释去日期；占位与注释中性化 |
| iot | 无 | 有（hall 配置注释、告警渠道标签） | 注释与渠道标签改「智能音箱 / 群机器人 Webhook」 |
| immersive 源与 `public/immersive/index.html` | 无 | 有（演示设备与面板标签） | entityId `media_player.xiaoai_living` → `media_player.voice_assistant_living`，名称「智能音箱」，标签「助手」，分类正则去掉品牌词；源与静态演示页同步 |
| 通用（styles / plugins / utils / auth） | 有（CSS 与安全注释） | 无（上游社交登录实现保留） | 去日期 |
| apps（diagnosis 等） | 无 | 有（示例文案） | 改「IM 发几张效果图」 |
| packages / screen / stats / aftersale / agent / kb / product / module / brand / system | 无 | 无（版权年份保留） | 复核通过 |

- 旧 entityId 全仓 0 残留；`public/plan-studio/index.html` 为第三方 MIT 构建产物，未改动；`dist-prod` 由本次构建重新生成。

### 2.3 文档 / 部署 / 脚本

| 范围 | 日期命中 | 品牌 / 脱敏命中 | 处理结果 |
|---|---|---|---|
| `docs/ha-digital-twin/docs/*`、`CHANGELOG.md` | 有（表头日期、核验日期、条目标题日期） | 有（设备平台称谓） | 改为「发布时核验」「发布时检查」；称谓改「iOS / Android」；产品版本号保留 |
| `docs/upstream-sync.md`、`docs/upstream-baseline.json`、`scripts/check-upstream.py` | 有（`releasedAt` / `verifiedAt`） | 无 | 改为 `release`（标签）与 `verifiedAgainstCommit`（commit 引用），脚本与文档同步 |
| `deploy/ha-stack/OPERATIONS.md` | 有（示例日志时间、备份文件名） | 无 | 改占位符 |
| `scripts/product-3d/products.example.json` | 无 | 有（产品名 / 型号前缀 / 来源） | 去品牌，型号改 `OSS-86-SW3`，来源改「公开资料」 |
| `docs/modules.md`、`NOTICE` | 无 | 有（渠道称谓） | 改「第三方支付」「小程序模板」；MIT 署名与版权行保留 |
| `README.md`、`AGENTS.md`、`docs/agent-mcp.md`、`docs/architecture.md` | 有（协议版本日期） | 无 | 展示层改为自动协商与 `server/discover` 说明，示例用占位 / 省略版本头 |
| `THIRD-PARTY-NOTICES.md`、`CONTRIBUTING.md`、`SECURITY.md`、`deploy/local/README.md` | 无 | 无 | 复核通过；本地演示账号为本地验收配套，`SECURITY.md` 已注明仅本地验证 |

### 2.4 SQL / 配置 / 非 saas 后端模块

| 范围 | 处理结果 |
|---|---|
| `backend/sql/init/03-schema.sql`（自有表注释） | 「小爱音箱」→「智能音箱」；「企业微信机器人」→「群机器人 Webhook」；支付 / 社交渠道注释中性化；示例内网地址改 `127.0.0.1`；约束与审计列未动 |
| `backend/sql/init/04-seed.sql`、`migrations/1.0.7.sql`、`1.0.8.sql` | 演示手机号掩码、演示客户 / 项目名中性化、第三方 ERP 名改「主流 ERP 系统」；审计时间戳与幂等守卫未动 |
| `backend/config/application-local.yaml.example`、`application-local.yaml` | 注释个人测试号与示例库名中性化；示例口令统一 `CHANGE_ME`；清理外部个人短链 / 博客链接；社交登录配置键保留（上游 JustAuth） |
| `application.yaml` | MCP 配置注释去日期；模型提供方注释去品牌词；版本号 `1.0.16` |
| 上游 `yudao-module-system` / `infra` / `fms` / `yudao-framework` | 只读扫描：第三方集成属上游必要互操作，主代码无硬编码密钥；测试夹具示例号码 / 邮箱不进运行时配置，按上游保留；无自有内容改动 |

## 3. 可重复门禁

```bash
python3 scripts/check-content-hygiene.py
# PASS content hygiene: 0 命中（日期 / 第三方品牌词 / 敏感信息）
```

- 扫描对象：`git ls-files` 跟踪文件（排除上游 MIT 模块、第三方构建产物、运行数据与二进制）。
- 放行项：协议版本常量文件、版权年份、SQL 种子 / 迁移的审计时间戳、`CHANGELOG.md`、许可证与第三方声明、上游社交登录配置。
- 退出码：`0` 通过，`1` 有命中；命中行输出 `[类别] 文件:行号  文本` 便于定位。

## 4. 结论

- 全仓逐板块核对完成：自有内容中的硬编码日期、第三方品牌词与敏感信息均已清理，MCP 协议版本标识仅作为协议协商常量保留，展示层不再出现具体日期。
- 上游 MIT 代码、版权年份、数据库审计时间戳与 `CHANGELOG` 发布记录按白名单保留；第三方集成接口与配置键按必要互操作保留并登记在案。
- 未新增 Maven / npm / Python 依赖，未新增数据库表或迁移脚本。
## 5. v1.0.24 复核

- 删除 `frontend/admin/src/components/Tinyflow/`（未登记许可且无引用的第三方打包产物）与无引用死素材（`public/ajreport`、`public/diy-defaults`、`src/assets/audio`、`src/assets/imgs/diy`、`src/assets/imgs/iot/device.png`、`src/assets/map/json/china.json`）。
- `backend/yudao-server/src/main/resources/application.yaml`：验证码水印置空、swagger 标题 / 描述 / 联系邮箱 / 许可改为本项目信息（去除个人邮箱与上游品牌残留）。
- `frontend/admin/README.md` 替换为项目本地说明；新增 `CODE_OF_CONDUCT.md`（无日期、无第三方品牌词）。
- `docs/deployment.md`、`deploy/prod/*`、`docs/3d-space-package.md`、`AGENTS.md` 等新增内容按门禁要求编写，不含硬编码日期、第三方品牌词与敏感信息。
- 复跑 `python3 scripts/check-content-hygiene.py`：0 命中。

## 6. v1.0.25 复核

- **改动面**：新增 `customer.context.query` / `customer.qa.archive` / `customer.qa.list` 三个 MCP 工具、`crm_qa_archive` 表与 `/saas/customer/qa-archive/*` 接口、`/capture/` 手机采集静态页、接待上传转写接口与手机号自动匹配；没有引入新的第三方依赖与素材。
- **隐私**：客户上下文中手机号统一脱敏（`138****8000`），MCP 工具审计入参中手机号为脱敏值；音频只在内存中转发不落盘；`customer.qa.archive` 的 `refs` 仅接受合法 JSON，非法文本丢弃；测试用机器人 Key、临时 LLM 配置与本地 ASR 配置在验收后清理/禁用，不在仓库与文档中记录令牌。
- **合规门禁**：`python3 scripts/check-content-hygiene.py` 0 命中；新增测试数据手机号使用白名单示例号，文档不写具体日期与受限品牌词。
- **结构校验**：`verify-schema.py` 通过（145 DO / 241 表，租户忽略表登记完整）；`mvn -B -pl yudao-module-saas test` 通过。
- **README 预览截图**：`docs/images/` 新增 5 张界面预览（`web-preview.png` 及 `preview-dashboard / preview-plan-designer / preview-plan-share / preview-capture-mobile.png`），均为本地演示环境实拍：3D 方案演示、经营工作台、方案设计器、客户分享页、门店语音采集 H5；仅含中性演示数据与占位号码（如 `13800138000`），不含真实客户信息、密钥、内网地址或第三方素材；截图以二进制图片随仓库分发，不参与文本门禁扫描。
- **补充验收**：真实 Chrome 9/9 通过（登录、经营工作台、接待工作台、知识库文档、Agent API Key、3D 空间、手机采集 H5 登录与接待选择，0 JS 报错 / 0 5xx）；临时知识库文档经 MCP `kb.search` 返回引用后清理（3/3）；本机 8766 语音服务已为 `0.0.28`，`/v1/health` 正常、`/v1/audio/transcriptions` 已注册并启用鉴权（401）；本机本地 OpenAI 兼容模型完成真实对话 6/6（客户/项目上下文注入、回答命中演示客户与项目、返回归档标记并落库可溯源），临时配置、会话与归档记录均已清理。

## 7. v1.1.0 复核

- **改动面**：管理后台壳层（四组导航 / 全局搜索）、经营工作台（当前项目主卡 / 图表下钻 / 成员负荷）、项目管理（卡片总览 / 总览抽屉 / 任务看板拖拽回滚 / 交付时间轴）；新增后端只读接口 `GET /saas/search/global`、`GET /saas/stats/workbench/member-workload`、`GET /saas/stats/workbench/member-workload/tasks`、`GET /saas/stats/workbench/category-detail`、`GET /saas/project/overview`，项目分页新增 `signStatus` 过滤；无新表、无新迁移、无新依赖、MCP 工具仍为 60 个。
- **隐私与权限**：全局搜索手机号统一脱敏（11 位保留前 3 后 4，输出不含原号），客户 / 项目 / 接待走部门数据范围，产品区分本租户与公开产品；类型级权限不足时不查询不返回；ID 全为字符串避免精度丢失；`coverUrl` 无真实缩略图时使用程序化线稿，不引用外部图片。
- **合规门禁**：`python3 scripts/check-content-hygiene.py` 0 命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 0 diff（145 DO / 241 表）；无 schema / 表变更。
- **验证**：`mvn -B -o -pl yudao-module-saas test` 142/142 通过（含 `GlobalSearchServiceTest` 7、`WorkbenchWorkloadTest` 8、`ProjectOverviewServiceImplTest` 4）；admin 生产构建通过；本地栈重建部署后 Playwright（Chromium）27/27 通过：登录、侧栏四组折叠持久化、工作台当前项目卡、趋势 / 品类 / 成员负荷下钻、项目总览 / 看板 / 时间轴、`⌘+K` 搜索并直达客户、卡片 / 表格切换、看板拖拽失败回滚与成功持久化、搜索直达路由、待办目标页 query、1440 / 1920 / 390 无横向溢出、0 控制台错误（除故意 abort 的失败注入）与 0 个 5xx。
- **数据清理**：验收用临时演示客户 / 项目 / 任务 / 凭证 / 品类 / 方案 / 成员数据与历史聊天测试残留已清理；README 截图仅显示中性演示数据与脱敏手机号，不含「你好」等测试残留。

## 8. v1.1.1 复核

- **改动面**：后端工作台 / 月历 / 成员负荷 / 全局搜索 / 项目读写统一按部门数据范围收束，新增业务错误 `1100005012`；前端补齐无财务权限与无对话记录权限降级、工作台抽屉视口挂载、全局搜索最近访问、390 / 768 移动端布局与看板任务键盘 / 触屏移动；无新表、无新迁移、无新依赖、MCP 工具仍为 60 个。
- **隐私与权限**：全局搜索手机号继续脱敏，最近访问仅存 `type / title / route` 三个字段，明确排除副标题与手机号；受限账号搜索不返回其他门店客户 / 项目 / 任务；跨门店项目详情 / 矩阵 / 总览 / 更新 / 状态 / 删除 / 批量删除 / 任务状态均返回 `1100005012`；工作台无财务权限时不请求凭证接口，无对话记录权限时不请求会话 / 日历接口，受限账号验证 0 个 401/403 响应与 0 条权限错误提示。
- **合规门禁**：`python3 scripts/check-content-hygiene.py` 0 命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 0 diff（145 DO / 241 表）；文档不记录测试账号、密码、令牌或真实手机号。
- **验证**：`mvn -B -o -pl yudao-module-saas test` 158/158 通过（新增 `DeptScopeUtilsRawScopeTest` 6、`ProjectTaskSearchMapperScopeTest` 2、`ProjectScopeGuardTest` 6、`MyBatisScriptXmlTest` 1、`DeptTreeServiceImplPermissionTest` 1，更新 `ProjectOverviewServiceImplTest` 4）；`mvn -B -o -DskipTests package` 24 模块 BUILD SUCCESS；admin 生产构建通过；本地栈 Playwright（Chromium）83/83 通过，覆盖桌面回归、最近访问、看板拖拽回滚与持久化、390 / 768 移动端、无财务权限降级、受限账号搜索隔离与跨部门直链拒绝；0 控制台错误（除故意 abort 的失败注入）与 0 个 5xx。
- **README 预览截图**：新增 `docs/images/preview-mobile-workbench.png`（390px 工作台实拍，中性演示项目与占位数据，不含测试门店 / 客户名称）；原有桌面预览图沿用 v1.1.0 实拍；项目封面均为程序化 SVG 线稿，未引入外部素材。
- **数据清理**：验收用临时门店 / 角色 / 账号 / 客户 / 项目 / 任务 / 凭证 / 品类 / 方案与菜单授权已清理，Redis 缓存同步失效；回复与文档不保留测试账号凭据。

## 9. v1.1.2 隐私脱敏 / 安全 / 图片元数据复核

### 9.1 扫描口径与可重复门禁

- 新增 `scripts/check-release-privacy.py`：扫描 git 跟踪文件中的手机号、身份证号、邮箱、私钥、Token / 口令赋值、内网 IP、个人绝对路径，并检查栅格图片的 EXIF / GPS / 软件与文本元数据。
- 放行口径（避免误报）：示例占位 `13800138000`、掩码 `138****8000` / `138****0000`、`*.example.com`、`127.0.0.1`、`localhost`、`CHANGE_ME`、`REPLACE_WITH_*`、`${ENV_VAR}` 引用；上游 MIT 模块、第三方构建产物、运行数据、锁文件与二进制素材跳过；超长行（压缩 bundle / base64）跳过凭据规则。
- 用法：

```bash
python3 scripts/check-release-privacy.py            # 0 命中退出 0，有命中退出 1
python3 scripts/check-release-privacy.py --verbose  # 打印通过统计
```

- 与既有门禁配合：`python3 scripts/check-content-hygiene.py`（日期 / 品牌词 / 通用敏感信息）+ `python3 scripts/check-release-privacy.py`（隐私 / 凭据 / 路径 / 图片元数据）。

### 9.2 文本扫描结论

- 扫描对象：`.env*`、SQL 种子与迁移、后端 saas 源码与注释、前端源码、文档、脚本、测试夹具；上游 system / infra / fms / framework 模块按既有口径只读保留。
- 复核结果：自研范围内未发现真实手机号、身份证号、个人邮箱、私钥、硬编码 Token / 口令、内网私有地址或个人绝对路径；环境变量示例（`deploy/.env.example`、`deploy/ha-stack/.env.example`、`deploy/local/.env.local.example`、前端 `.env.*`）口令字段为空、`REPLACE_WITH_*` 或环境变量占位，无真实凭据。
- 种子账号：演示管理员 `admin` 口令为 bcrypt 哈希，邮箱 `admin@example.com`、手机号为空，属本地演示占位；`SECURITY.md` 已要求首次登录立即修改。
- 门禁实跑：`scripts/check-content-hygiene.py` 0 命中；`scripts/check-release-privacy.py` 0 文本命中、0 图片元数据问题（日志 `/tmp/v112_hygiene.log`、`/tmp/v112_privacy_scan.log`）。

### 9.3 截图人工复核（`docs/images/` 11 张）

- 逐张人工目检：`web-preview`、`preview-dashboard`、`preview-global-search`、`preview-project-board`、`preview-project-cards`、`preview-project-overview`、`preview-project-timeline`、`preview-plan-designer`、`preview-plan-share`、`preview-capture-mobile`、`preview-mobile-workbench`。
- 未发现：真实手机号（仅占位号 `13800138000` 与掩码 `138****0001`）、个人邮箱、Token / 密钥、完整敏感 URL、公网地址、真实客户 / 员工姓名、浏览器个人数据或第三方品牌产品。
- 任务负责人以角色称谓出现（管理员 / 林工 / 陈工 / 周工），非真实个人。
- **演示名称已完成虚构化脱敏**：截图内演示项目 / 小区名统一为「大锅小区 3-1801 智能整装」「大锅小区·全屋智能施工」「大锅样板间」，均为完全虚构的演示占位名称，不对应任何真实小区、楼盘或客户；README、官网展示页与全部截图已同步替换，源码注释、测试与 SQL 种子中的示例名称同口径处理。

### 9.4 图片元数据

- 50 张跟踪栅格图片（PNG/JPG）经 Pillow EXIF / info 字段与 PNG 原始块（tEXt / iTXt / zTXt）双重扫描：无 EXIF、无 GPS IFD、无软件 / 作者 / 版权 / 描述 / 注释文本块（日志 `/tmp/v112_image_meta.log`）。
- 保留的 `srgb`、`transparency`、JFIF 密度为渲染必需属性，不属于隐私元数据；未对画面、尺寸、格式做改动。
- 二进制素材（GLB / 字体 / SVG / 音视频）不在文本门禁与图片 EXIF 扫描范围；其来源与许可见 `docs/license-audit.md`。

### 9.5 凭据与路径残留复核

- 全仓未跟踪真实 `.env` 文件；`.env.local` / `.env.production` 等本地配置不入库。
- 未发现个人绝对路径出现在自研源码、文档、脚本与种子数据中；上游测试夹具中的 FTP 路径按上游保留。

### 9.6 v1.1.6 全历史隐私治理

- **提交身份归一**：对全部历史提交与标签执行重写，author / committer / annotated tag tagger 统一为 GitHub noreply 身份，去掉因改写失效的签名；旧个人邮箱不再出现在任何可达提交元数据或提交 / 标签消息中。
- **历史树内容治理**：全历史树中的具体城市 / 地址示例、品牌字面量与个人绝对路径统一替换为中性占位（示例体验店 / 示例地址 / 总部 HA / 演示机房 / 值班师傅 / 总仓 / 示例门店等），并重写全部 tag 指向改写后提交，任何版本 checkout 均不再包含具体业务地址示例；公共行政区划基础数据与 3D 规划器的公开城市坐标表按公共地理数据保留（不含个人或业务地址）。
- **门禁升级**：`scripts/check-release-privacy.py` 新增 Git 元数据门禁——全部分支 / 远程分支 / 标签（排除平台自动生成的 `refs/pull/*` 与 `refs/remotes/pull/*` 临时合并 ref）可达提交的 author / committer email、annotated tag tagger email 以及提交 / 标签消息中的邮箱仅允许 `*@users.noreply.github.com` 与 `noreply@github.com`；新增可选 `RELEASE_PRIVACY_EXTRA_TERMS`（逗号或换行分隔）用于发布前手工扫描额外私密词，不把具体地域词硬编码进公开仓库；CI hygiene job 使用 `fetch-depth: 0` 覆盖全历史。
- **实跑结果**：当前跟踪文件与全部历史树对额外私密词 0 命中；全部可达提交与 annotated tag 元数据合规；发布前已执行 `RELEASE_PRIVACY_EXTRA_TERMS=... python3 scripts/check-release-privacy.py --verbose`。
- **平台边界**：GitHub 对强制推送前的旧 SHA 页面可能保留平台侧缓存，仓库 API 与 refs 无法删除该缓存；仓库内所有分支、标签、Release 与当前历史已全部指向重写后的干净对象。

### 9.7 演示名称虚构化专项清理

- **名称统一**：演示客户 / 项目 / 方案 / 小区名称统一为完全虚构的「大锅小区」「大锅样板间」「演示·大锅样板间」（公开检索无同名真实小区），不对应任何真实楼盘、地址或客户；覆盖 README、官网展示页、源码注释与示例值、测试、SQL 种子与迁移、前端表单示例、沉浸式演示数据。
- **截图与官网**：`docs/images/` 11 张预览图与 `docs/showcase/assets/` 11 张 WebP 同步重绘 / 重生成，Vision OCR 与逐张目检旧演示名称 0 命中；`https://www.cnsymi.cn/open-smart-space/` 已替换为脱敏后的展示页与素材，真实 Chrome 验证 16 张图片全部加载、0 报错。
- **本地演示库**：`crm_customer` / `prj_project` / `plan_main` / `plan_doc` / `crm_aftersale` 中的演示名称原地更新，全库文本字段与 Redis 复扫旧名称 0 命中，未重启本地服务。
- **仓库历史重置**：旧 GitHub 仓库及其中旧提交、32 个标签、32 个 Release、已合并 PR 页面整体删除并以同名仓库重新发布，仅保留基于脱敏工作树的 `v1.1.6` 单次提交、标签与 Release；`main` 与远端均不再包含旧名称、旧截图或旧提交可达历史。
- **平台边界**：第三方已存在的 fork 由其他 GitHub 用户独立持有，不受本仓库重置控制；维护方可清理的仓库、分支、标签、Release 与官网展示资产已全部完成脱敏。

### 9.8 v1.1.7 示例值与宣传文案复核

- **示例值统一**：OpenAPI `@Schema` 示例、测试夹具、源码注释与表单占位中的小区 / 样板间 / 详细地址 / 客户名称统一为「大锅小区」「大锅样板间」「演示·大锅样板间」或中性占位（示例省 / 示例市 / 示例区 / 演示客户），不再包含与真实小区、楼盘、街道或人物重名的示例；仓库、账套、辅助核算、供应商、部门、FRP 服务端、Agent Key 与客户导入模板等其余城市 / 城区 / 公司 / 环境类示例统一为「示例市示例区」「示例科技有限公司」「示例数字科技有限公司」「示例智能科技有限公司」「示例总仓」「示例门店」「示例分公司」「示例 frps」「门店助手-演示」；FMS 测试夹具与相关源码注释中的城市称呼同步改为示例占位；公开行政区划编码与公共地理数据保留。
- **全链路复核**：README、官网展示页、`docs/images/` 11 张预览图、`docs/showcase/assets/` 11 张 WebP、源码示例、测试、SQL 种子与 `frontend/admin/dist-prod` 构建产物复扫旧演示名称 0 命中；截图 / WebP 经 Vision OCR 复核 0 命中。
- **官网与文案**：`docs/showcase/index.html` 的 `og:description` 与 `meta description` 软化宣传性表述；全页扫描并移除「全程可见」「一键」「完整业务闭环」「ALL IN ONE」等绝对化或夸大表述；README 清理「最多」「最低」「最小 / 最大」「最新」「一键」「完整」等非必要用法，保留可验证的功能上限与数值；线上 `https://www.cnsymi.cn/open-smart-space/` 与仓库展示页一致。
- **历史与发布**：重写 Git 历史并同名重建 GitHub 仓库，仅保留 v1.1.7 单提交、单 `v1.1.7` 标签与单 Release；旧提交 / 标签 / Release / PR 页面均已清理；未跟踪的本地私有文档不纳入提交、Release 附件或快照；公开合集 `symi-daguo/ai` 根 README 的 Open Smart Space 版本同步为 1.1.7。
- **平台边界**：第三方已存在的 fork 由其他 GitHub 用户独立持有，不纳入处理范围。


### 9.9 v1.1.8 接待需求确认单 → 方案草稿脱敏复核

- **范围**：仅修改 `open-smart-space` 仓库；未改动 `digital-human-corpus` 与智能家居 AI 工作台。
- **数据与示例**：新增迁移只增加结构化列 `crm_requirement.plan_id` 与局部索引，不写入任何客户数据；草稿说明只拼接当前需求确认单已有字段，不追加手机号、真实客户或凭据；测试与文档使用中性占位名称。
- **公开内容**：版本号、MCP 工具数（61）、迁移与接口说明同步至 README、AGENTS、docs 与 CHANGELOG；未跟踪私有草稿不提交；构建产物与临时截图 / 日志在提交前清理。
- **门禁**：`scripts/check-content-hygiene.py` 与 `scripts/check-release-privacy.py --verbose` 结果为 0 命中（最终结果见 CHANGELOG v1.1.8）。


### 9.10 v1.2.0 双产品线分工迭代脱敏复核

- **范围**：仅修改 `open-smart-space` 仓库（B 侧）；未改动 A 侧（智能家居 AI 工作台）的代码与数据库，不提交私有草稿 / PDF。
- **数据与示例**：`1.2.0.sql` 仅增加结构化列 `plan_main.ai_ext_plan_id / ai_cover_url / ai_synced_at`（对外扩展字段），不写入真实客户数据；`PlanAiServiceTest` 使用模拟 A 服务与中性占位名称，测试密钥使用 `test-api-key-placeholder`（非真实凭据）；发给 A 的 `rawInput` 只拼接方案名称 / 编号、客户名称、项目、说明、房间名与明细数量，不包含手机号或密钥。
- **对外边界**：`AISERVICE_*` 仅通过环境变量注入，文档只写占位符；`POST /admin-api/saas/plan/{id}/ai-draft` 失败消息只带 HTTP 状态与上游短提示，不回显 API Key 或上游响应全文；3D 性能实测、备份恢复与回滚演练、上游季度对齐记录均使用实测结果与中性描述，不写入真实口令、内网地址或个人路径。
- **公开内容**：版本号（1.2.0）、迁移与接口说明同步至 README、AGENTS、docs、`docs/showcase/index.html` 与 CHANGELOG；`scripts/check-license-headers.py` 仅给自有源码补 AGPL-3.0-only 头部，上游 MIT 文件保持原样。
- **门禁**：`scripts/check-content-hygiene.py`、`scripts/check-release-privacy.py` 与 `scripts/check-license-headers.py` 全部 0 命中（最终结果见 CHANGELOG v1.2.0）。


### 9.11 v1.2.1 发布前终验与加固脱敏复核

- **修复范围**：仅修改 `open-smart-space`（B 侧）生产部署配置（`deploy/prod/config/application-prod.yaml`、`deploy/prod/docker-compose.yml`）、文档与本地演示库数据清理；未改 A 仓库、未改业务代码与数据库结构（无新表、无新迁移）。
- **生产配置**：日志目录改为独立宿主机挂载 `./logs:/app/logs`，日志文件名显式 `yudao-server.log`，不包含密钥、口令或内部地址；`mem_limit` 为资源上限常量。
- **文档**：新增 `docs/runtime-log-disk-audit.md` 仅记录容器名、资源数值、日志级别统计与问题结论，不含主机绝对路径、口令、租户 / 客户身份信息；所有公开文档与展示页不写硬编码日期与第三方品牌词。
- **本地数据**：仅清理逻辑删除的历史验收残留与测试会话，保留「大锅小区 / 大锅样板间 / 演示·大锅样板间」中性演示数据；`plan_main.ai_*` 全空、API Key 仅保留演示 Key 且库内仅存前缀与哈希。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁与 Chrome 验收均 0 命中 / 0 阻断错误（最终结果见 CHANGELOG 1.2.1）。


### 9.12 v1.2.2 剩余风险与观察项收口脱敏复核

- **范围**：仅修改 `open-smart-space`（B 侧），未改 A 仓库；未改数据库结构（无新表、无新迁移）；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **生产实测**：生产完整栈在独立临时环境以随机口令与自签证书运行，验收后临时 `.env`、证书、数据、日志、脚本与容器/网络全部清理；仓库不保留任何临时文件；文档仅记录数值与结论，不含口令、密钥、token 或宿主机绝对路径。
- **配置清理**：基础配置不再包含上游硬编码默认加密口令与未使用第三方 AI 示例网关 / 占位密钥；本地随机密钥仅存于 gitignored 的 `.env.local`，公开模板仅使用空值或占位符；旧演示密文本地重加密后未残留解密明文。
- **3D 降级与验收**：新增源码文件保留 AGPL-3.0-only 头；文档与规格不含第三方浏览器品牌词；Chrome 验收临时数据（点位图标、上传文件、MCP 临时 Key/授权/审计、mock A 配置与进程、下载 CSV、方案 `ai_*` 回填）均已清理并核对基线。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁与未跟踪公开新文件同规则扫描 0 命中（最终结果见 CHANGELOG 1.2.2）。

### 9.13 v1.2.3 收口与跨端对齐脱敏复核

- **范围**：仅修改 `open-smart-space`（B 侧），A 仓库保持只读未改；无新表、无新迁移、无新增依赖；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **跨端契约文档**：仅记录 A 侧公开路由、字段与权限口径（`order:write` / `content:read` / `content:generate`），不含 A 的密钥、令牌、内部地址或数据库内容；B 侧 mock 与测试未写入真实客户信息。
- **生产与验证码实测**：隔离 prod 栈与验证码临时覆盖文件均在独立临时副本 / 临时文件中执行，临时口令、自签证书、日志、容器、网络、卷、目录与覆盖文件已全部清理，仓库不保留 `.env`、证书、data、logs；验证码开启态字体缓存结论按数值与边界记录，不含宿主机路径。
- **交互验收与修复**：产品图片排序与看板触屏拖拽使用临时上传 1×1 PNG 与演示项目任务，验后已删除临时图片行 / 文件行并恢复任务状态；测试脚本与截图位于 `/tmp`，验收后已清理；新增 / 修改源码保留 AGPL-3.0-only 头。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁、未跟踪公开新文件手动同规则隐私扫描均 0 命中（最终结果见 CHANGELOG 1.2.3）。

### 9.14 v1.2.4 导航与顶栏 UI 重构脱敏复核

- **范围**：仅调整管理后台布局、样式与中英文案，未改数据库、未改后端菜单与权限数据、未新增依赖；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **文案与截图**：新增 `layout.openChat / layout.imIcon / layout.accountMenu` 均为中性功能文案；验证截图与脚本位于仓库外任务目录，不进入仓库、不含真实客户信息与密钥；浏览器验收使用本地演示账号与无头模式。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁均 0 命中（最终结果见 CHANGELOG 1.2.4）。

### 9.15 v1.2.5 伙伴需求补齐与宽屏响应式脱敏复核

- **范围**：仅修改 `open-smart-space`（B 侧），伙伴原始需求材料始终留在仓库外独立目录，未复制、未提交原始采集包、报价 CSV、联系人、电话或门店身份信息；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **新增内容脱敏**：新表/新接口/新页面/菜单与种子只使用通用业务词（跟进记录、丢单原因、应收台账、项目变更单、设备/保修/二次上门），演示数据沿用中性名称「大锅小区 / 大锅样板间 / 演示·大锅样板间」；`docs/partner-requirements-matrix.md` 只保留通用需求编号、摘要、板块/路由/API/表与处置结论，不含伙伴名称、城市、联系人或价格成本数据。
- **验证数据清理**：真实接口与数据库闭环使用 `V125-` 前缀测试记录（跟进、丢单、应收节点/收款、变更单、方案副本、售后工单），验证后按 id 硬删除并恢复原客户字段，残留计数 0；浏览器验收仅只读页面与打开弹窗，未新增持久数据。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁与未跟踪公开新文件同规则扫描均 0 命中（最终结果见 CHANGELOG 1.2.5）。

### 9.16 v1.2.6 设计规范落地与展示页脱敏复核

- **范围**：仅前端样式/首屏模板/异常页文案、展示页 HTML 与设计/验收文档、版本号与 CI 门禁；不改数据库、接口契约与业务逻辑，不新增依赖；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **新增内容脱敏**：`DESIGN.md`、`docs/ui-audit/v1.2.6-design-standardization.md`、`docs/modules.md`、`docs/ui-*-standard.md` 与 `CHANGELOG.md` 只含通用设计术语、组件/路由/版本号与中性验收数据，不含真实客户、伙伴名称、人名、电话、邮箱、内网地址、服务器路径、密钥或本地绝对路径；验收截图与脚本不进入仓库。
- **展示页复核**：`docs/showcase/index.html` 保持 `lang="zh-CN"`、跳转主链接、语义化章节、11 张中性演示截图与 AGPL-3.0 声明；版本标记 v1.2.6 与 244 张表口径与仓库一致；不含旧版 241 表、旧演示名称或真实业务数据。
- **门禁**：内容门禁、发布隐私门禁、许可证头门禁、设计契约门禁与未跟踪公开新文件同规则扫描均 0 命中（最终结果见 CHANGELOG 1.2.6）。

### 9.17 v1.2.7 UI 收口与五态覆盖脱敏复核

- **范围**：仅 `frontend/admin` 样式 / 交互基础设施 / 权限守卫文案、展示页 HTML、设计 / 验收文档、门禁脚本与版本号；不改数据库、接口契约与业务逻辑，不新增依赖；两份私有未跟踪文件保持未跟踪、未修改、未提交。
- **新增内容脱敏**：`palette.ts` / `tokens.css` 仅含 401 个中性颜色键值与 Token，不含品牌素材或客户配色；`uiFeedback.ts`、`NetworkStatusBar.vue`、`RouteErrorBoundary.vue`、`TableEmptyState`、`useMediaQuery` 仅含通用状态文案与路由路径；`docs/ui-audit/v1.2.7-*.md`、`DESIGN.md`、README、CHANGELOG、AGENTS 与 standards 文档只含通用组件 / 路由 / 版本号与中性验收数据，不含真实客户、伙伴名称、人名、电话、邮箱、内网地址、服务器密码、密钥或本地绝对路径。
- **展示页复核**：`docs/showcase/index.html` 保持 `lang="zh-CN"`、跳转主链接、语义化章节、11 张中性演示截图与 AGPL-3.0 声明；版本 v1.2.7、数据表 244 张口径与仓库一致；强调色统一品牌主色 `#2157ac`，无旧色 `#2f5bea` / `#4f7dff`、旧版本 v1.2.6 或旧表数 241。
- **清理复核**：颜色迁移 codemod、路由清单、验收脚本与截图均留在仓库外临时目录并在发布前删除；未在仓库新增无效文件、日志、截图或构建产物；`git status` 除两份私有文件外仅包含本次版本化改动。
- **门禁**：设计契约门禁 56/56 PASS；内容门禁、发布隐私门禁、许可证头门禁与未跟踪公开新文件同规则扫描均 0 命中（最终结果见 CHANGELOG 1.2.7）。
